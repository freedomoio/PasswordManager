package org.passman.model;

public interface TableService {
    boolean add(Entry data);
    boolean delete(Entry data);
    boolean update(Entry old, Entry oth);
    Entry queryByName(String name);
    Entry queryByUrl(String url);
}
