package org.passman;

import javafx.application.Application;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.passman.controller.ConnectController;
import org.passman.data.Locales;
import org.passman.data.Stages;

import javafx.event.ActionEvent;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public class Main extends Application {
    public static void main(String[] args) {
        launch(args);
    }
    @FXML
    private Menu data;

    private Locales locale = Locales.ZH_CN;
    private final Map<String, Stage> stageMap = new HashMap<>();
    @Override
    public void start(Stage stage) throws Exception {
        stageMap.put(Stages.Main.getName(), stage);
        FXMLLoader loader = new FXMLLoader(Main.class.getResource("app.fxml"), locale.getBundle());
        Parent root = loader.load();
        stage.setTitle("密码本");
        stage.setScene(new Scene(root));

        stage.show();
    }
    public void setLocale(Locales locale){
        this.locale = locale;
    }
    public Locales getLocale(){
        return this.locale;
    }

    /**
     * 对于这种 onAction绑定来说
     * 可见度必须是public/protected
     * 返回类型必须是void
     * 参数只能是void或者javafx.event.ActionEvent event
     */
    @FXML
    public void connect(ActionEvent e){// TODO:还有问题，需要在点击确定后消灭窗口
        FXMLLoader loader = new FXMLLoader(Main.class.getResource("comp/connect_pop.fxml"), locale.getBundle());
        MenuItem item = (MenuItem) e.getSource();
        Window main = item.getParentPopup().getOwnerWindow();
        try{
            // 先构造 stage
            Stage pop = stageMap.getOrDefault(Stages.ConnectPop.getName(), null);
            if(pop == null){
                pop = new Stage();
                pop.setScene(new Scene(loader.load()));
                pop.initOwner(main);
                stageMap.put(Stages.ConnectPop.getName(), pop);
            }
            pop.showAndWait();
            ConnectController conn = loader.getController();
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setContentText(conn.getPath());
            alert.showAndWait();
        }catch(Exception ex){
            Alert err = new Alert(Alert.AlertType.ERROR);
            err.setContentText(ex.getMessage());
            err.showAndWait();
        }
    }
}
