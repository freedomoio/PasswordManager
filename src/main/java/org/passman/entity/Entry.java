package org.passman.entity;

import java.util.Objects;
import java.util.UUID;

/**
 * Designing for the database transmission.
 * @param uuid       The identifier. Using {@code UUID.randomUUID()} to generate.
 * @param name       The name of the entry.
 * @param url        The url of the account.
 * @param user       The username of the account. And this is a piece of ciphering text.
 * @param password   The password of the account. And this is a piece of ciphering text.
 * @param createTime The date of the creating entry.
 * @param updateTime The last update date of the entry.
 */
public record Entry(UUID uuid, String name, String url, byte[] user, byte[] password, String createTime, String updateTime) {
    @Override
    public String toString() {
        return name + '/' + url;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Entry entry)) return false;
        return Objects.equals(uuid, entry.uuid);
    }

    @Override
    public int hashCode() {
        return uuid.hashCode();
    }
}
