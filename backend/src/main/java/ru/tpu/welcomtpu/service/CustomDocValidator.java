package ru.tpu.welcomtpu.service;

import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

/**
 * Валидация doc-JSON кастомной карточки (custom_details.payload) и извлечение plain-текста.
 * Правила — зеркало фронтенд-редактора (frontend/src/custom/model.js readDocument):
 * doc -> paragraph/heading/blockquote/bulletList/orderedList/listItem -> text/hardBreak,
 * marks: bold/italic/underline/strike/link (link требует http(s) href).
 * Картинки при AI-генерации запрещены (валидатор используется и там, и в сохранении карточки).
 */
public final class CustomDocValidator {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final Map<String, String> BLOCK_CHILDREN = Map.of(
            "doc", "blocks", "blockquote", "blocks", "bulletList", "listItem",
            "orderedList", "listItem", "listItem", "blocks");

    private CustomDocValidator() {
    }

    /**
     * Бросает IllegalArgumentException с человекочитаемой причиной, если doc не по схеме.
     *
     * @param allowImages true при сохранении карточки (картинки с загруженными ассетами легитимны),
     *                    false при AI-генерации (нейронка не может создать ассеты)
     */
    public static void validate(String payload, boolean allowImages) {
        validateBlocks(root(payload).get("content"), 0, allowImages);
    }

    /** Строгий вариант для генераций: без картинок. */
    public static void validate(String payload) {
        validate(payload, false);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> root(String payload) {
        Map<String, Object> doc;
        try {
            doc = JSON.readValue(payload, Map.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("payload не JSON: " + e.getMessage());
        }
        if (!"doc".equals(doc.get("type"))) {
            throw new IllegalArgumentException("корень должен быть doc");
        }
        return doc;
    }

    /** Plain-текст документа (для content карточки) — как documentText во фронте. */
    @SuppressWarnings("unchecked")
    public static String documentText(String payload) {
        try {
            return documentText((Map<String, Object>) JSON.readValue(payload, Map.class)).trim();
        } catch (Exception e) {
            return "";
        }
    }

    @SuppressWarnings("unchecked")
    private static String documentText(Map<String, Object> node) {
        if (node == null) {
            return "";
        }
        if ("text".equals(node.get("type"))) {
            Object text = node.get("text");
            return text == null ? "" : text.toString();
        }
        Object content = node.get("content");
        if (!(content instanceof List<?> list)) {
            return "";
        }
        // как documentText во фронте: внутри параграфа слитно, между блоками через пробел
        String sep = "paragraph".equals(node.get("type")) ? "" : " ";
        StringBuilder sb = new StringBuilder();
        for (Object child : list) {
            if (sb.length() > 0 && !sep.isEmpty()) {
                sb.append(sep);
            }
            if (child instanceof Map<?, ?> m) {
                sb.append(documentText((Map<String, Object>) m));
            }
        }
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    private static void validateBlocks(Object content, int depth, boolean allowImages) {
        if (depth > 4 || !(content instanceof List<?> list)) {
            throw new IllegalArgumentException("пустой или слишком глубокий блок");
        }
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> nodeMap)) {
                throw new IllegalArgumentException("узел не объект");
            }
            Map<String, Object> node = (Map<String, Object>) nodeMap;
            String type = String.valueOf(node.get("type"));
            switch (type) {
                case "paragraph" -> validateInline(node.get("content"));
                case "heading" -> {
                    Object attrs = node.get("attrs");
                    int level = attrs instanceof Map<?, ?> a && a.get("level") instanceof Number n
                            ? n.intValue() : -1;
                    if (level < 1 || level > 3) {
                        throw new IllegalArgumentException("heading level должен быть 1..3");
                    }
                    validateInline(node.get("content"));
                }
                case "blockquote", "bulletList", "orderedList", "listItem" -> {
                    String childKind = BLOCK_CHILDREN.get(type);
                    Object inner = node.get("content");
                    if (!(inner instanceof List<?> innerList) || innerList.isEmpty()) {
                        throw new IllegalArgumentException("пустой " + type);
                    }
                    boolean firstChecked = false;
                    for (Object child : innerList) {
                        String childType = String.valueOf(((Map<?, ?>) child).get("type"));
                        boolean ok = "blocks".equals(childKind)
                                ? childType.equals("paragraph") || childType.equals("heading")
                                || childType.equals("blockquote") || childType.equals("bulletList")
                                || childType.equals("orderedList") || childType.equals("listItem")
                                : childType.equals("listItem");
                        if (!ok) {
                            throw new IllegalArgumentException(
                                    "%s не может содержать %s".formatted(type, childType));
                        }
                        if (type.equals("listItem")) {
                            if (!firstChecked && !childType.equals("paragraph")) {
                                throw new IllegalArgumentException("listItem начинается с paragraph");
                            }
                            firstChecked = true;
                        }
                        validateBlocks(((Map<String, Object>) child).get("content"), depth + 1, allowImages);
                    }
                }
                case "image" -> {
                    if (!allowImages) {
                        throw new IllegalArgumentException("картинки в генерации запрещены");
                    }
                    validateImage(node);
                }
                default -> throw new IllegalArgumentException("неизвестный тип узла " + type);
            }
        }
    }

    /** image: src — URL сайта или /assets/<id>; width 1..100; align left/center/right. */
    private static void validateImage(Map<String, Object> node) {
        Map<String, Object> attrs = node.get("attrs") instanceof Map<?, ?> a
                ? (Map<String, Object>) a : Map.of();
        String src = attrs.get("src") == null ? "" : attrs.get("src").toString();
        boolean okSrc = src.matches("(?i)^https?://.+") || src.matches("^/assets/[\\w.-]+$");
        if (!okSrc) {
            throw new IllegalArgumentException("image.src должен быть http(s) URL или /assets/<id>");
        }
        Object width = attrs.get("width");
        if (width instanceof Number n && (n.intValue() < 1 || n.intValue() > 100)) {
            throw new IllegalArgumentException("image.width должен быть 1..100");
        }
        Object align = attrs.get("align");
        if (align != null && !List.of("left", "center", "right").contains(align.toString())) {
            throw new IllegalArgumentException("image.align должен быть left/center/right");
        }
    }

    /** paragraph/heading содержат только text/hardBreak; text непустой, marks известны. */
    @SuppressWarnings("unchecked")
    private static void validateInline(Object content) {
        if (content == null) {
            return; // пустой paragraph допустим (как во фронте)
        }
        if (!(content instanceof List<?> list)) {
            throw new IllegalArgumentException("content должен быть массивом");
        }
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> nodeMap)) {
                throw new IllegalArgumentException("узел не объект");
            }
            Map<String, Object> node = (Map<String, Object>) nodeMap;
            String type = String.valueOf(node.get("type"));
            if (type.equals("hardBreak")) {
                continue;
            }
            if (!type.equals("text")) {
                throw new IllegalArgumentException("в параграфе только text");
            }
            String text = node.get("text") == null ? "" : node.get("text").toString();
            if (text.isEmpty()) {
                throw new IllegalArgumentException("пустой text-узел");
            }
            Object marks = node.get("marks");
            if (marks instanceof List<?> markList) {
                for (Object m : markList) {
                    Map<String, Object> mark = (Map<String, Object>) m;
                    String mt = String.valueOf(mark.get("type"));
                    if (!List.of("bold", "italic", "underline", "strike", "link").contains(mt)) {
                        throw new IllegalArgumentException("неизвестная метка " + mt);
                    }
                    if (mt.equals("link")) {
                        Object attrs = mark.get("attrs");
                        String href = attrs instanceof Map<?, ?> a && a.get("href") != null
                                ? a.get("href").toString() : "";
                        if (!href.matches("(?i)^https?://.+")) {
                            throw new IllegalArgumentException("link без корректного href");
                        }
                    }
                }
            }
        }
    }
}
