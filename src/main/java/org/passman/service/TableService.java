package org.passman.service;

import org.passman.dto.InputEntry;
import org.passman.entity.Entry;
import org.passman.vo.EntryView;

import java.util.List;
import java.util.UUID;

public interface TableService {
    boolean addEntry(InputEntry entry);
    List<EntryView> getAllEntries();

    /**
     * Using to decrypt the username and password on showing information.
     */
    String decrypt(byte[] cipherText);
    boolean deleteEntry(UUID uuid);
    boolean updateEntry(UUID id, InputEntry entry);
    List<Entry> queryAll();
    List<Entry> getByPrefix(String prefix);
    String getTableName();
    boolean verifyFail();
    void closeTable();
}
