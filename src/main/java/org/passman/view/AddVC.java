package org.passman.view;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;

import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.passman.model.bean.UserInput;

public class AddVC {
    @FXML
    private TextField name;
    @FXML
    private TextField url;
    @FXML
    private TextField username;
    @FXML
    private PasswordField password;
    private boolean input = false;
    public UserInput getInput(){
        return input ? new UserInput(name.getText(), url.getText(), username.getText(), password.getText()) : null;
    }

    @FXML
    public void close(ActionEvent e){
        Stage stage = (Stage) ((Node) e.getSource()).getScene().getWindow();
        StringBuilder error = new StringBuilder();
        if(checkNotNull(name)){
            error.append("The name can't be empty.\n");
        }
        if(checkNotNull(username)){
            error.append("The username can't be empty.");
        }
        if(!error.isEmpty()){
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.initOwner(stage);
            alert.setContentText(error.toString());
            alert.showAndWait();
        }

        if(checkNotNull(password)){
            Alert alert = new Alert(Alert.AlertType.WARNING, "The password is empty, do you want to continue?", ButtonType.OK, ButtonType.NO);
            alert.initOwner(stage);
            alert.showAndWait();
            if(alert.getResult() == ButtonType.NO) return;
        }
        input = true;
        stage.close();
    }
    private boolean checkNotNull(TextField field){
        return field != null && field.getText().isEmpty();
    }
}
