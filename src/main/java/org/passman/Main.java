package org.passman;

import javafx.application.Application;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.passman.model.Locales;
import org.passman.model.Table;
import org.passman.model.bean.BaseInfo;
import org.passman.model.bean.UserInput;
import org.passman.view.AddVC;
import org.passman.view.ConnectVC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Main page of the application.
 */
public class Main extends Application {
    private static Main main;
    private static final Logger LOGGER = LoggerFactory.getLogger("Main");
    // the default locale is Chinese.
    private Locales locale = Locales.ZH_CN;
    private Table nowTable = null;
    @FXML
    private ListView<BaseInfo> list;
    @FXML
    private Label tableName;
    @FXML
    private Menu data;

    private static final SimpleDateFormat TIME_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm::ss");
    private SimpleDateFormat showTime = TIME_FORMAT;

    public static Main getInstance(){
        return Main.main;
    }
    public static void main(String[] args) {
        launch(args);
    }
    public void setLocale(Locales locale){
        this.locale = locale;
    }
    public Locales getLocale(){
        return this.locale;
    }

    @Override
    public void start(Stage stage) throws Exception {
        FXMLLoader loader = new FXMLLoader(Main.class.getResource("app.fxml"), this.locale.getBundle());
        Parent root = loader.load();
        stage.setTitle("密码本");
        stage.setScene(new Scene(root));
        stage.show();
    }
    /**
     * 对于这种 onAction绑定来说
     * 可见度必须是public/protected
     * 返回类型必须是void
     * 参数只能是void或者javafx.event.ActionEvent event
     */
    @FXML
    public void connect(ActionEvent e){
        FXMLLoader loader = new FXMLLoader(Main.class.getResource("comp/connect_pop.fxml"), this.locale.getBundle());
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

            // 检查路径存在性
            File dir = new File(path);
            if(!dir.exists()){
                throw new RuntimeException("The file is not found.");
            }
            nowTable = new Table(dir.getPath());
            this.tableName.setText(nowTable.getTableName());
            data.getItems().get(1).setDisable(false);
            showTable();// 展示所有内容
        }catch(Exception ex){
            alert(ex.getMessage());
        }
    }
    @FXML
    public void addData(ActionEvent e){
        FXMLLoader loader = new FXMLLoader(Main.class.getResource("comp/add_entry.fxml"), this.locale.getBundle());
        Window main = ((MenuItem) e.getSource()).getParentPopup().getOwnerWindow();

        UserInput input = null;
        try{
            Stage stage = new Stage();
            stage.setScene(loader.load());
            stage.initOwner(main);
            stage.showAndWait();

            AddVC add = loader.getController();
            input = add.getInput();
            nowTable.add(input);
        }catch(Exception ex){
            alert(ex.getMessage());
        }


    }
    private void showTable(){
        if(nowTable == null) return;
        var res = nowTable.queryAll();
        list.getItems().clear();
        ObservableList<BaseInfo> ol = list.getItems();
        ol.addAll(res);
        list.refresh();
    }
    public static void alert(String message){
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error");
        alert.setContentText(message);
        alert.showAndWait();
    }

    @Override
    public void init() throws Exception {
        main = this;
    }
    public static String getTimeNow(){
        return TIME_FORMAT.format(new Date());
    }
    public void setShowTimeFormat(String format) throws IllegalArgumentException{
        this.showTime = new SimpleDateFormat(format);
    }
    public Date getTime(String date) throws ParseException{
        return this.showTime.parse(date);
    }
}
