package org.passman.view.controller;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.MenuItem;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.passman.Controller;

public class MainVC {// app.fxml
    private final Controller control = Controller.getInstance();
    /**
     * 对于这种 onAction绑定来说
     * 可见度必须是public/protected
     * 返回类型必须是void
     * 参数只能是void或者javafx.event.ActionEvent event
     */
    @FXML
    public void connect(ActionEvent e){
        FXMLLoader loader = new FXMLLoader(Controller.class.getResource("comp/connect_pop.fxml"), control.getLocale().getBundle());
        MenuItem item = (MenuItem) e.getSource();
        Window main = item.getParentPopup().getOwnerWindow();
        String path = null;
        try{
            // 先构造 stage
            Stage pop = new Stage();
            pop.setScene(new Scene(loader.load()));
            pop.initOwner(main);
            pop.showAndWait();
            // 需要在此等到窗口关闭然后获取数据
            ConnectVC conn = loader.getController();
            path = conn.getPath();
        }catch(Exception ex){
            ex.printStackTrace();
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Error");
            alert.setHeaderText("Unknown Error");
            alert.showAndWait();
            return;
        }
    }
}
