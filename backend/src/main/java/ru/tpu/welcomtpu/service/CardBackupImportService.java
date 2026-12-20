package ru.tpu.welcomtpu.service;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class CardBackupImportService {
    private static final String IDENTIFIER = "[a-z][a-z0-9_]*";
    private static final Pattern INSERT = Pattern.compile(
            "INSERT INTO public\\.\"(" + IDENTIFIER + ")\" \\(([^)]++)\\) VALUES \\((.*)\\)", Pattern.DOTALL);
    private static final Pattern COLUMN = Pattern.compile("\"(" + IDENTIFIER + ")\"");
    private static final Pattern LITERAL = Pattern.compile(
            "\\s*('(?:[^']++|'')*+'|NULL|TRUE|FALSE|[+-]?\\d+(?:\\.\\d+)?(?:[Ee][+-]?\\d+)?)\\s*(,|$)");
    private static final Set<String> CARD_TABLES = Set.of("cards", "card_sources", "event_details",
            "statistic_details", "person_details", "media_details", "qr_details", "custom_details",
            "card_assets", "tags", "card_tags");

    private final JdbcTemplate jdbc;

    public record Result(int added, int skipped, int missingImages) {}

    @Transactional
    public Result importCards(String backup) {
        var rows = parse(backup);
        var cards = rows.getOrDefault("cards", List.of());
        if (cards.isEmpty()) throw invalid("В копии нет карточек");

        var added = new HashSet<String>();
        var assetExists = new HashMap<String, Boolean>();
        var tagIds = new HashMap<String, String>();
        int missingImages = 0;
        try {
            for (var card : cards) {
                card.put("published_at", null);
                card.put("publish_at", null);
                if (insert("cards", card) != 0) added.add(card.get("id"));
            }
            for (var entry : rows.entrySet()) {
                String table = entry.getKey();
                if (Set.of("cards", "tags", "card_tags").contains(table)) continue;
                for (var row : entry.getValue()) {
                    if (!added.contains(row.get("card_id"))) continue;
                    if (table.equals("card_sources")) row.remove("id");
                    String assetColumn = table.equals("person_details") ? "photo_asset_id" : "asset_id";
                    String asset = row.get(assetColumn);
                    if (asset != null && !assetExists.computeIfAbsent(asset, this::hasAsset)) {
                        missingImages++;
                        if (table.equals("card_assets")) continue;
                        row.put(assetColumn, null);
                    }
                    insert(table, row);
                }
            }
            var tagNames = new HashMap<String, String>();
            for (var row : rows.getOrDefault("tags", List.of())) {
                tagNames.put(required(row, "id"), required(row, "name"));
            }
            for (var link : rows.getOrDefault("card_tags", List.of())) {
                if (!added.contains(link.get("card_id"))) continue;
                var name = tagNames.get(link.get("tag_id"));
                if (name == null) throw invalid("Для карточки отсутствует тег в копии");
                link.put("tag_id", tagIds.computeIfAbsent(name, this::findOrCreateTag));
                insert("card_tags", link);
            }
        } catch (DataIntegrityViolationException e) {
            throw invalid("Карточки или их связи несовместимы с текущей базой. Импорт отменён");
        } catch (org.springframework.jdbc.BadSqlGrammarException e) {
            throw invalid("Столбцы копии несовместимы с текущей версией базы. Импорт отменён");
        }
        return new Result(added.size(), cards.size() - added.size(), missingImages);
    }

    private boolean hasAsset(String id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM public.assets WHERE id = ?)",
                Boolean.class, id));
    }

    private String findOrCreateTag(String name) {
        jdbc.update("INSERT INTO public.tags (name) VALUES (?) ON CONFLICT DO NOTHING", name);
        return jdbc.queryForObject("SELECT id FROM public.tags WHERE name = ?", String.class, name);
    }

    private int insert(String table, Map<String, String> row) {
        var columns = row.keySet().stream().map(column -> "\"" + column + "\"").toList();
        var placeholders = java.util.Collections.nCopies(columns.size(), "?");
        // PostgreSQL определяет тип параметров по столбцам INSERT, включая UUID, JSONB и enum.
        var values = row.values().stream().map(value -> new SqlParameterValue(Types.OTHER, value)).toArray();
        return jdbc.update("INSERT INTO public.\"" + table + "\" (" + String.join(", ", columns)
                + ") VALUES (" + String.join(", ", placeholders) + ") ON CONFLICT DO NOTHING", values);
    }

    private static Map<String, List<Map<String, String>>> parse(String source) {
        if (!source.stripLeading().startsWith("-- WelcomeTPU database backup (data only)")) {
            throw invalid("Выберите SQL-копию, скачанную из админки WelcomeTPU");
        }
        if (!source.stripTrailing().endsWith("\nCOMMIT TRANSACTION;")) {
            throw invalid("Файл SQL-копии обрывается");
        }
        var rows = new LinkedHashMap<String, List<Map<String, String>>>();
        var statement = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < source.length(); i++) {
            char current = source.charAt(i);
            if (!quoted && current == '-' && i + 1 < source.length() && source.charAt(i + 1) == '-') {
                while (i + 1 < source.length() && source.charAt(i + 1) != '\n') i++;
                continue;
            }
            if (current == '\'') quoted = !quoted;
            if (current == ';' && !quoted) {
                readStatement(statement.toString().strip(), rows);
                statement.setLength(0);
            } else {
                statement.append(current);
            }
        }
        if (quoted || !statement.toString().isBlank()) throw invalid("Файл SQL-копии обрывается");
        return rows;
    }

    private static void readStatement(String statement, Map<String, List<Map<String, String>>> rows) {
        if (statement.isEmpty() || statement.equals("BEGIN TRANSACTION") || statement.equals("COMMIT TRANSACTION")
                || statement.startsWith("TRUNCATE TABLE ") && statement.endsWith(" RESTART IDENTITY CASCADE")) return;
        var insert = INSERT.matcher(statement);
        if (!insert.matches()) throw invalid("В файле найдена команда вне формата SQL-копии WelcomeTPU");
        var table = insert.group(1);
        if (!CARD_TABLES.contains(table)) return;

        var row = new LinkedHashMap<String, String>();
        var values = LITERAL.matcher(insert.group(3));
        int offset = 0;
        for (var rawColumn : insert.group(2).split(",", -1)) {
            var column = COLUMN.matcher(rawColumn.strip());
            values.region(offset, values.regionEnd());
            if (!column.matches() || row.containsKey(column.group(1)) || !values.lookingAt()) {
                throw invalid("Некорректная строка таблицы " + table);
            }
            String value = values.group(1);
            row.put(column.group(1), switch (value) {
                case "NULL" -> null;
                default -> value.startsWith("'") ? value.substring(1, value.length() - 1).replace("''", "'") : value;
            });
            offset = values.end();
        }
        if (offset != values.regionEnd() || !values.group(2).isEmpty()) {
            throw invalid("Число значений не совпадает с числом столбцов в " + table);
        }
        required(row, table.equals("cards") || table.equals("tags") ? "id" : "card_id");
        rows.computeIfAbsent(table, ignored -> new ArrayList<>()).add(row);
    }

    private static String required(Map<String, String> row, String column) {
        String value = row.get(column);
        if (value == null || value.isBlank()) throw invalid("В копии отсутствует значение " + column);
        return value;
    }

    private static ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
