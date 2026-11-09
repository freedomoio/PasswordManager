package org.passman.view;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import org.passman.model.bean.Entry;
import org.passman.util.ButtonHoverAnim;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public class UpdateVC {
    @FXML
    private TextField name, url, user;
    @FXML
    private PasswordField password;
    @FXML
    private Button submit;
    private String promptName, promptURL;

    private boolean ok = false;
    public Entry getUpdate(){
        if(!ok) return null;
        return new Entry(UUID.randomUUID(), name.getText(), url.getText(), user.getText().getBytes(StandardCharsets.UTF_8), password.getText().getBytes(StandardCharsets.UTF_8), null, null);
    }
    public UpdateVC(){}
    public UpdateVC(String name, String url){
        this.promptName = name;
        this.promptURL = url;
    }

    @FXML
    private void close(ActionEvent event){
        Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
        this.close(stage);
    }
    private void close(Stage stage){
        if(stage != null){
            stage.close();
            ok = true;
        }
    }
    @FXML
    private void initialize(){
        this.name.setPromptText(promptName);
        this.url.setPromptText(promptURL);
        password.setOnKeyPressed(e->{
            if(e.getCode() == KeyCode.ENTER){
                Stage stage = (Stage) ((Node) e.getSource()).getScene().getWindow();
                this.close(stage);
            }
        });
        ButtonHoverAnim.install(submit, "#4f6ef7", "#3b57d9");
    }
}
