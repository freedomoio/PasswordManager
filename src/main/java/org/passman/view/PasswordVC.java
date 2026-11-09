package org.passman.view;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import org.passman.Main;
import org.passman.util.ButtonHoverAnim;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

public class PasswordVC {
    private boolean shouldVerify;
    @FXML
    private PasswordField pwd;
    @FXML
    private PasswordField repeatPwd;
    @FXML
    private Label repeatLabel;
    @FXML
    private Button submit;

    public PasswordVC(){}
    public PasswordVC(boolean verify){
        this.shouldVerify = verify;
    }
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
        Stage stage = (Stage) ((Node)e.getSource()).getScene().getWindow();
        close(stage);
    }
    private void close(Stage stage){
        String res = pwd.getText();
        String repeat = repeatPwd.getText();
        if(res == null || res.isEmpty()){
            Alert alert = new Alert(Alert.AlertType.WARNING, Main.getInstance().translate("warning.password.empty"), ButtonType.YES, ButtonType.NO);
            alert.showAndWait();
            if(alert.getResult() == ButtonType.NO) return;
        }else if(shouldVerify && !Objects.equals(res, repeat)){
            repeatPwd.setText("");
            Alert alert = new Alert(Alert.AlertType.ERROR, Main.getInstance().translate("error.password.mismatch"));
            alert.showAndWait();
            return;
        }
        input = true;
        if(stage != null){
            stage.close();
        }
    }
    @FXML
    public void initialize(){
        ButtonHoverAnim.install(submit, "#4f6ef7", "#3b57d9");
        if(this.shouldVerify){
            this.submit.setLayoutY(this.submit.getLayoutY()+26);
            this.repeatLabel.setVisible(true);
            this.repeatPwd.setVisible(true);
            this.repeatPwd.setOnKeyPressed(t -> {
                if (t.getCode() == KeyCode.ENTER) {
                    Stage stage = (Stage) ((Node) t.getSource()).getScene().getWindow();
                    close(stage);
                }
            });
        }else{
            this.pwd.setOnKeyPressed(t->{
                if(t.getCode() == KeyCode.ENTER){
                    Stage stage = (Stage) ((Node) t.getSource()).getScene().getWindow();
                    close(stage);
                }
            });
        }
    }
}
