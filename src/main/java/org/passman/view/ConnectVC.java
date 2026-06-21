package org.passman.view;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

@Deprecated(since = "0.4")
public class ConnectVC {
    @FXML
    private TextField connectPath;
    private boolean input;
    public ConnectVC(){}
    public String getPath(){
        if(!input) return null;
        return connectPath.getText();
    }

    /**
     * 需要一个close方法来关闭窗口，否则确定按钮没有任何作用
     * @param e
     */
    @FXML
    public void close(ActionEvent e){
        Stage stage = (Stage) ((Node) e.getSource()).getScene().getWindow();
        input = true;
        stage.close();
    }
}
