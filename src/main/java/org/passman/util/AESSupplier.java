package org.passman.util;

import org.passman.model.DerivedKeyExpiredException;
import org.passman.model.crypto.bean.KeyImpl;
import org.passman.service.CryptoService;
import org.passman.service.impl.CryptoServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class AESSupplier implements AutoCloseable {
    private final AtomicReference<KeyImpl> keyRef = new AtomicReference<>();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor((r -> {
        Thread t = new Thread(r);
        t.setDaemon(true);
        return t;
    }));
    private final CryptoService cryptoService = new CryptoServiceImpl();
    private final Logger LOGGER = LoggerFactory.getLogger("AESSupplier");

    public AESSupplier() {
    }

    public AESSupplier(byte[] masterPassword, byte[] salt) {
        this.unlock(masterPassword, salt);
    }

    public void unlock(byte[] masterPassword, byte[] salt) {
        KeyImpl key = keyRef.get();
        if (key != null) key.clear();
        KeyImpl res = cryptoService.derive(masterPassword, salt);
        keyRef.set(res);
        timer.schedule(()->{
            res.clear();
            keyRef.set(null);
        }, 20L, TimeUnit.SECONDS);
    }

    /**
     * get the derived key.
     *
     * @return derived key
     */
    public byte[] getKey() throws DerivedKeyExpiredException {
        KeyImpl key = keyRef.get();
        if (key == null) {
            throw new DerivedKeyExpiredException("No Derived key in it.");
        }
        byte[] temp = key.getKey();
        if (temp == null) throw new DerivedKeyExpiredException("The generated derived key is Expired.");
        return temp;
    }

    public boolean existsKey() {
        return keyRef.get() != null;
    }

    public void close() {
        KeyImpl key = this.keyRef.get();
        if (key != null) key.close();
        this.timer.shutdownNow();
    }
}
