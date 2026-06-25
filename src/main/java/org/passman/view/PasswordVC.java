package org.passman.view;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.PasswordField;
import javafx.stage.Stage;

import java.nio.charset.StandardCharsets;

public class PasswordVC {
    @FXML
    private PasswordField pwd;

    /**
     *
     * @return byte[] nullable
     */
    public byte[] getPassword(){
        return input ? pwd.getText().getBytes(StandardCharsets.UTF_8) : null;
    }
    private boolean input;

    @FXML
    private void close(ActionEvent e){
        String res = pwd.getText();
        if(res == null || res.isEmpty()){
            Alert alert = new Alert(Alert.AlertType.WARNING, "The password is empty. Do you want to continue?", ButtonType.YES, ButtonType.NO);
            alert.showAndWait();
            if(alert.getResult() == ButtonType.NO) return;
        }
        input = true;
        ((Stage) ((Node) e.getSource()).getScene().getWindow()).close();
    }
}
