package ru.tpu.welcomtpu.model;

public enum CardType {
    FACT("Факт"),
    STORY("История"),
    EVENT("Мероприятие"),
    STATISTIC("Статистика"),
    PERSON("Персона"),
    MEDIA("Медиа"),
    QR("QR-код"),
    /** Произвольная карточка: content хранит JSON для WYSIWYG-рендера. */
    CUSTOM("Кастом");

    private final String label;

    CardType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
