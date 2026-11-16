package org.passman.dao;

import org.apache.ibatis.annotations.Param;
import org.passman.entity.Entry;
import org.passman.entity.MetaData;

import java.util.List;
import java.util.UUID;

public interface TableDao {
    int insertEntry(@Param("data") Entry data);
    int delete(@Param("uuid") UUID uuid);
    int update(@Param("entry") Entry oth);
    Entry queryById(@Param("uuid") UUID uuid);
    List<Entry> queryByPrefix(@Param("prefix") String prefix);
    List<Entry> queryAll();
    MetaData queryMetaData();
    int deleteMetaData();
    int insertMetaData(MetaData data);
    void createMainTable();
    void createMetaTable();
    void createNameIndex();
}
