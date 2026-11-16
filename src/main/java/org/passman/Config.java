package org.passman;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Properties;

public class Config {
    private static final Logger LOGGER = LoggerFactory.getLogger(Config.class.getSimpleName());
    private static final Path CONFIG_DIR = Paths.get(System.getProperty("user.home"), ".passman");
    private static final Path CONFIG_FILE = CONFIG_DIR.resolve("config.properties");
    private static final Properties PROS = new Properties();
    public static final byte[] MAGIC_NUMBER = "PASSMAN\\x01".getBytes(StandardCharsets.UTF_8);
    static{
        if(!Files.exists(CONFIG_DIR) || !Files.isDirectory(CONFIG_DIR)){
            try {
                Files.createDirectory(CONFIG_DIR);
            } catch (IOException e) {
                LOGGER.error("Create Directory failed.");
            }
        }
        if(Files.exists(CONFIG_FILE)){
            try{
                InputStream fileIn = Files.newInputStream(CONFIG_FILE);
                PROS.load(fileIn);
            }catch(IOException e){
                LOGGER.error("Some IOException occurred.", e);
            }
        }else{
            try{
                Files.createFile(CONFIG_FILE);
            }catch(IOException e){
                LOGGER.error("Some IOException occurred.", e);
            }
        }
    }
    private static final String LAST_TABLE_DIR = "last.dir";
    public static Path getLastDir(){
        if(!PROS.containsKey(LAST_TABLE_DIR)) return null;
        return Path.of(PROS.getProperty(LAST_TABLE_DIR));
    }
    public static void setLastDir(Path lastDir){
        if(!Files.exists(lastDir) || !Files.isDirectory(lastDir)) return;
        PROS.setProperty(LAST_TABLE_DIR, lastDir.toString());
    }
    public static void save(){
        try{
            PROS.store(Files.newBufferedWriter(CONFIG_FILE, StandardCharsets.UTF_8, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE), Config.class.getName());
        }catch(IOException e){
            LOGGER.error("IOException occurred.", e);
        }
    }
    public static byte[] getMagicNumber(){
        return MAGIC_NUMBER.clone();
    }
}
