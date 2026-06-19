package org.passman.model;

import org.passman.model.bean.BaseInfo;
import org.passman.model.bean.Entry;
import org.passman.model.bean.UserInput;

import java.util.List;

public interface TableService {
    boolean add(UserInput data);
    boolean delete(Entry data);
    boolean update(Entry old, Entry oth);
    Entry queryByName(String name);
    Entry queryByUrl(String url);
    List<BaseInfo> queryAll();
}
