package ru.tpu.welcomtpu.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.Writer;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * Резервное копирование БД средствами JDBC (без pg_dump — его нет в рантайм-контейнере).
 * Формат: SQL-скрипт с TRUNCATE ... CASCADE и INSERT'ами по всем таблицам public-схемы.
 * Восстановление: psql -f backup.sql (порядок таблиц внутри дампа разрешается TRUNCATE-ом,
 * а вставки идут в порядке зависимостей, вычисленном по FK).
 */
@Service
@RequiredArgsConstructor
public class DatabaseBackupService {

    private final JdbcTemplate jdbcTemplate;

    /** Дамп данных всех таблиц public-схемы в writer (SQL-текст). */
    public void dump(Writer out) throws IOException {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables " +
                "WHERE table_schema = 'public' AND table_type = 'BASE TABLE' " +
                "ORDER BY table_name", String.class);
        if (tables.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "В схеме public не найдено таблиц");
        }

        PrintWriter w = out instanceof PrintWriter pw ? pw : new PrintWriter(out);
        w.println("-- WelcomeTPU database backup (data only)");
        w.println("-- Generated: " + Instant.now());
        w.println("BEGIN TRANSACTION;");
        w.println();
        w.println("TRUNCATE TABLE " + joinQualified(tables) + " RESTART IDENTITY CASCADE;");
        w.println();

        for (String table : orderedByDependencies(tables)) {
            dumpTable(w, table);
        }

        w.println();
        w.println("COMMIT TRANSACTION;");
        w.flush();
        if (w.checkError()) {
            throw new IOException("Ошибка записи дампа");
        }
    }

    /** Порядок таблиц: сначала те, от которых нет FK-зависимостей (топологическая сортировка). */
    private List<String> orderedByDependencies(List<String> tables) {
        var dependsOn = new java.util.HashMap<String, java.util.Set<String>>();
        for (String t : tables) {
            dependsOn.put(t, new java.util.HashSet<>());
        }
        for (var row : jdbcTemplate.queryForList(
                "SELECT c.relname AS child, p.relname AS parent " +
                "FROM pg_constraint con " +
                "JOIN pg_class c ON c.oid = con.conrelid " +
                "JOIN pg_class p ON p.oid = con.confrelid " +
                "JOIN pg_namespace n ON n.oid = c.relnamespace " +
                "WHERE con.contype = 'f' AND n.nspname = 'public'")) {
            String child = (String) row.get("child");
            String parent = (String) row.get("parent");
            if (dependsOn.containsKey(child) && dependsOn.containsKey(parent) && !child.equals(parent)) {
                dependsOn.get(child).add(parent);
            }
        }

        List<String> ordered = new ArrayList<>();
        var remaining = new java.util.LinkedHashSet<>(tables);
        while (!remaining.isEmpty()) {
            boolean progress = false;
            for (var it = remaining.iterator(); it.hasNext(); ) {
                String t = it.next();
                if (remaining.stream().noneMatch(dependsOn.get(t)::contains)) {
                    ordered.add(t);
                    it.remove();
                    progress = true;
                }
            }
            if (!progress) { // цикл FK — вставляем остаток как есть
                ordered.addAll(remaining);
                break;
            }
        }
        return ordered;
    }

    private void dumpTable(PrintWriter w, String table) {
        String qualified = qualified(table);
        List<String> columns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns " +
                "WHERE table_schema = 'public' AND table_name = ? ORDER BY ordinal_position",
                String.class, table);

        w.println("-- " + table);
        jdbcTemplate.query("SELECT * FROM " + qualified, (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
            try {
                ResultSetMetaData md = rs.getMetaData();
                String colList = columns.stream().map(c -> "\"" + c + "\"")
                        .collect(java.util.stream.Collectors.joining(", "));
                // курсор уже стоит на первой строке (RowCallbackHandler вызывается построчно)
                do {
                    StringBuilder row = new StringBuilder("INSERT INTO ").append(qualified)
                            .append(" (").append(colList).append(") VALUES (");
                    for (int i = 1; i <= md.getColumnCount(); i++) {
                        if (i > 1) {
                            row.append(", ");
                        }
                        row.append(literal(rs, md, i));
                    }
                    row.append(");");
                    w.println(row);
                } while (rs.next());
            } catch (Exception e) {
                throw new IllegalStateException("Ошибка дампа таблицы " + table, e);
            }
        });
        w.println();
    }

    /** SQL-литерал значения с учётом типа колонки. */
    private String literal(ResultSet rs, ResultSetMetaData md, int col) throws Exception {
        Object v = rs.getObject(col);
        if (v == null) {
            return "NULL";
        }
        int type = md.getColumnType(col);
        if (type == Types.BOOLEAN || type == Types.BIT) {
            return rs.getBoolean(col) ? "TRUE" : "FALSE";
        }
        if (type == Types.NUMERIC || type == Types.INTEGER || type == Types.BIGINT
                || type == Types.SMALLINT || type == Types.TINYINT
                || type == Types.FLOAT || type == Types.DOUBLE || type == Types.REAL) {
            return v.toString();
        }
        if (v instanceof OffsetDateTime odt) {
            return quote(odt.toInstant().atOffset(ZoneOffset.UTC).toString());
        }
        if (v instanceof LocalDateTime ldt) {
            return quote(ldt.toString());
        }
        if (v instanceof java.sql.Timestamp ts) {
            return quote(ts.toLocalDateTime().toString());
        }
        if (v instanceof java.sql.Date d) {
            return quote(d.toLocalDate().toString());
        }
        if (v instanceof java.sql.Time t) {
            return quote(t.toLocalTime().toString());
        }
        if (v instanceof java.util.UUID u) {
            return quote(u.toString());
        }
        if (v instanceof byte[] bytes) {
            // decode формат hex: \x...
            return "decode('" + java.util.HexFormat.of().formatHex(bytes) + "', 'hex')";
        }
        if (v instanceof java.sql.Array arr) {
            StringBuilder sb = new StringBuilder("ARRAY[");
            Object[] elems = (Object[]) arr.getArray();
            for (int i = 0; i < elems.length; i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(elems[i] == null ? "NULL" : quote(elems[i].toString()));
            }
            return sb.append("]").toString();
        }
        return quote(v.toString());
    }

    /** Строковый литерал: standard_conforming_strings=on, экранируем только одинарные кавычки. */
    private static String quote(String s) {
        return "'" + s.replace("'", "''") + "'";
    }

    private static String qualified(String table) {
        return "public.\"" + table + "\"";
    }

    private static String joinQualified(List<String> tables) {
        return String.join(", ", tables.stream().map(DatabaseBackupService::qualified).toList());
    }
}
