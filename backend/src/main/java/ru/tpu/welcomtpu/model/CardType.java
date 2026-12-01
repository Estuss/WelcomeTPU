package ru.tpu.welcomtpu.model;

public enum CardType {
    FACT,
    STORY,
    EVENT,
    STATISTIC,
        PERSON,
    MEDIA,
    QR,
    /** Произвольная карточка: content хранит JSON для WYSIWYG-рендера. */
    CUSTOM
}
