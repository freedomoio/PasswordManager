package org.passman.view;

import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.fxml.FXML;

import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import org.passman.Main;
import org.passman.model.bean.Entry;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

public class AddVC {
    @FXML
    private TextField name;
    @FXML
    private TextField url;
    @FXML
    private TextField username;
    @FXML
    private PasswordField password;
    @FXML
    private PasswordField repeatPassword;
    private boolean input = false;
    public Entry getInput(){
        return input ? new Entry(null, name.getText(), url.getText(), username.getText().getBytes(StandardCharsets.UTF_8), password.getText().getBytes(StandardCharsets.UTF_8), null, null) : null;
    }

    @FXML
    private void close(ActionEvent e){
        Stage stage = e == null ? null : (Stage) ((Node) e.getSource()).getScene().getWindow();
        close(stage);
    }
    private void close(Stage stage){
        StringBuilder error = new StringBuilder();
        Main main = Main.getInstance();
        if(checkNotNull(name)){
            error.append(main.translate("add.name.empty.error"));
            error.append('\n');
        }
        if(checkNotNull(username)){
            error.append(main.translate("error.add.username.empty"));
            error.append('\n');
        }
        // repeat password should match.
        if(!Objects.equals(password.getText(), repeatPassword.getText())){
            repeatPassword.setText("");
            error.append(main.translate("error.password.mismatch"));
            error.append('\n');
        }
        if(!error.isEmpty()){
            error.deleteCharAt(error.length() - 1);// erase the new line}
        }
        if(!error.isEmpty()){
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.initOwner(stage);
            alert.setContentText(error.toString());
            alert.showAndWait();
            return;
        }

        if(checkNotNull(password)){
            Alert alert = new Alert(Alert.AlertType.WARNING, Main.getInstance().translate("warning.password.empty"), ButtonType.OK, ButtonType.NO);
            alert.initOwner(stage);
            alert.showAndWait();
            if(alert.getResult() == ButtonType.NO) return;
        }
        int idx = url.getText().indexOf("www");
        if(idx != -1){
            String value = url.getText().substring(idx+3);
            url.setText(value);
        }

        input = true;
        if(stage != null){
            stage.close();
        }
    }
    private boolean checkNotNull(TextField field){
        return field != null && field.getText().isEmpty();
    }
    @FXML
    private void initialize(){
        EventHandler<KeyEvent> run = (KeyEvent e)->{
            if(e.getCode() == KeyCode.ENTER){
                Stage stage = (Stage) ((Node) e.getSource()).getScene().getWindow();
                close(stage);// can be null.
            }
        };
        username.setOnKeyPressed(run);
        password.setOnKeyPressed(run);
        repeatPassword.setOnKeyPressed(run);
    }
}
