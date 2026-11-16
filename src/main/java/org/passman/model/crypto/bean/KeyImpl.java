package org.passman.model.crypto.bean;

import java.util.Arrays;

public final class KeyImpl implements AutoCloseable{
    private byte[] key;

    /**
     * use {@code clone()} to forbid modifying the original data.
     * @return the stored key
     */
    public byte[] getKey() {
        return cleared ? null : this.key.clone();
    }
    public void setKey(byte[] key){
        if(this.key != null){
            Arrays.fill(this.key, (byte)0);
        }
        this.key = key.clone();
    }

    /**
     * mark a state of the key
     */
    private boolean cleared = false;
    public KeyImpl(byte[] key){
        this.key = key;
    }
    public KeyImpl(){}

    /**
     * overwrite the key array.
     */
    public void clear() {
        Arrays.fill(key, (byte) 0);
        this.cleared = true;
    }
    public boolean isCleared(){
        return this.cleared;
    }

    @Override
    public void close() {
        this.clear();
    }
}
