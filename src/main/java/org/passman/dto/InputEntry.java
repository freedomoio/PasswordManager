package org.passman.dto;

/**
 * Designing for the data of one input.
 * @param user     Use type {@code String}, because this is a piece of plaintext
 * @param password The same as above.
 */
public record InputEntry(String name, String url, String user, String password) {
}
