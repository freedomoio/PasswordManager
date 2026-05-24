package org.passman.model;

public enum Stages {
    Main("Main"), ConnectPop("ConnectPop");
    Stages(String name){
        this.name = name;
    }
    private final String name;
    public String getName(){
        return this.name;
    }
}
