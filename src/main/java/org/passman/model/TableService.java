package org.passman.model;

import org.passman.model.bean.Entry;

import java.util.List;

public interface TableService {
    boolean add(Entry data);
    boolean delete(Entry data);
    boolean update(Entry old, Entry oth);
    Entry queryByName(String name);
    Entry queryByUrl(String url);
    List<Entry> queryAll();

    void encrypt(byte[] masterPassword);
}
