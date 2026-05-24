package org.passman.view;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.passman.Controller;

public class AppView extends Application {
    private static AppView app;
    private static boolean initialized;
    public static AppView getApp(){
        if(initialized) return app;
        throw new RuntimeException("尚未初始化App，请等待。");// 因为要等到
    }
    public static void launchByController(String[] args){
        launch(args);
    }
    private final Controller controller = Controller.getInstance();
    @Override
    public void init() throws Exception {
        AppView.initialized = true;
        AppView.app = this;
    }

    @Override
    public void start(Stage stage) throws Exception {// TODO: 等待解决问题，需要修改app.fxml里的控件
        FXMLLoader loader = new FXMLLoader(Controller.class.getResource("app.fxml"), controller.getLocale().getBundle());
        Parent root = loader.load();
        stage.setTitle("密码本");
        stage.setScene(new Scene(root));
        stage.show();
    }
}
