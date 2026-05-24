package org.passman.controller;

import javafx.fxml.FXML;
import javafx.scene.control.TextField;

public class ConnectController {
    @FXML
    private TextField connectPath;
    public ConnectController(){}
    public String getPath(){
        return connectPath.getText();
    }
}
