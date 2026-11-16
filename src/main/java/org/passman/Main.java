package org.passman;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.beans.value.ObservableValue;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import org.passman.dto.InputEntry;
import org.passman.model.DerivedKeyExpiredException;
import org.passman.model.Locales;
import org.passman.service.TableService;
import org.passman.service.impl.TableServiceImpl;
import org.passman.entity.Entry;
import org.passman.util.ButtonHoverAnim;
import org.passman.util.PinyinUtil;
import org.passman.view.AddVC;
import org.passman.view.CreateVC;
import org.passman.view.PasswordVC;
import org.passman.view.UpdateVC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.passman.util.TranslationManager.translate;

/**
 * 程序主页
 */
public class Main extends Application {
    // 日志类
    private static final Logger LOGGER = LoggerFactory.getLogger("Main");
    // 默认的本地化为中文
    private Locales locale = Locales.ZH_CN;
    // 现在连接到的数据库文件
    private TableService nowTable = null;
    // 拼音缓存
    private final Map<UUID, String[]> pinyinCache = new HashMap<>();

    @FXML
    private ListView<Entry> list;
    @FXML
    private Menu data;
    @FXML
    private Label viewName, viewURL, viewShowName, viewShowURL, tableName,
            viewUser, viewPassword, viewShowUser, viewShowPassword;
    @FXML
    private Label status;
    @FXML
    private Button buttonInfor, buttonRemove, buttonUpdate;
    @FXML
    private TextField searchField;

    private final Timeline HIDDEN = new Timeline(new KeyFrame(Duration.seconds(5), t -> {
        viewUser.setVisible(false);
        viewPassword.setVisible(false);
        viewShowUser.setText("");
        viewShowPassword.setText("");
    }));
    private final Timeline SEARCH_DEBOUNCE = new Timeline(new KeyFrame(Duration.millis(100), t -> {
        if (nowTable == null) return;
        String pattern = searchField.getText().trim().toLowerCase(Locale.ROOT);
        if (pattern.isEmpty()) {
            showTable();
            return;
        }
        Set<Entry> merged = new LinkedHashSet<>(nowTable.getByPrefix(pattern));
        for (Entry entry : nowTable.queryAll()) {
            String[] pinyin = pinyinCache.get(entry.uuid());
            if (pinyin != null && (pinyin[0].contains(pattern) || pinyin[1].contains(pattern))) {
                merged.add(entry);
            }
        }
        ObservableList<Entry> ol = list.getItems();
        ol.clear();
        ol.addAll(merged);
        list.refresh();
    }));

    public static void main(String[] args) {
        try {
            Class.forName("org.passman.Config");
        } catch (ClassNotFoundException e) {
            LOGGER.error("'Config' class is not found.");
        }
        launch(args);
    }

    public void setLocale(Locales locale) {
        this.locale = locale;
    }

    public Locales getLocale() {
        return this.locale;
    }

    @Override
    public void start(Stage stage) throws Exception {
        FXMLLoader loader = new FXMLLoader(Main.class.getResource("app.fxml"), this.locale.getBundle());
        Parent root = loader.load();
        stage.setTitle("密码本");
        stage.setScene(new Scene(root));
        stage.show();
        stage.setOnCloseRequest(e -> Config.save());
    }
    @FXML
    public void create(ActionEvent e){
        FXMLLoader loader = new FXMLLoader(Main.class.getResource("comp/create.fxml"), this.locale.getBundle());
        MenuItem item = (MenuItem) e.getSource();
        Window main = item.getParentPopup().getOwnerWindow();

        DirectoryChooser dir = new DirectoryChooser();
        {
            Path path = Config.getLastDir();
            if(path != null && Files.isDirectory(path)) dir.setInitialDirectory(path.toFile());
        }
        File select = dir.showDialog(main);
        if(select == null) return;
        if(!select.isDirectory()){// although no way.
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setContentText(translate("warning.table.create.choose"));
            alert.showAndWait();
            return;
        }
        try{
            Stage stage = new Stage();
            stage.setScene(new Scene(loader.load()));
            stage.initOwner(main);
            CreateVC create = loader.getController();
            stage.showAndWait();

            String tableName = create.getTableName();

            if(tableName == null || tableName.isEmpty()) return;
            Path parent = select.toPath();
            Path mainTable = parent.resolve(tableName + ".vault");
            Path backupTable = parent.resolve(tableName + ".vault.bak");
            if (Files.exists(mainTable) || Files.exists(backupTable)) {
                Alert alert = new Alert(Alert.AlertType.ERROR);
                alert.setContentText(translate("error.create.duplicate_name"));
                alert.showAndWait();
                return;
            }

            Files.createFile(mainTable);
            Files.createFile(backupTable);
            nowTable = new TableServiceImpl(mainTable.toString(), ()->getPwd(false));

            Config.setLastDir(parent);
            this.tableName.setText(nowTable.getTableName());
            // don't need to show all the entries, cause' nothing inside.

            // enable all the unvisited element.
            data.getItems().get(2).setDisable(false);// enable the addEntry
        }catch(Exception ex){
            LOGGER.error(ex.getMessage(), ex);
        }
    }

    /**
     * 对于这种 onAction绑定来说
     * 可见度必须是public/protected
     * 返回类型必须是void
     * 参数只能是void或者javafx.event.ActionEvent event
     */
    @FXML
    public void connect(ActionEvent e) {
        MenuItem item = (MenuItem) e.getSource();
        Window main = item.getParentPopup().getOwnerWindow();

        FileChooser file = new FileChooser();
        file.getExtensionFilters().add(new FileChooser.ExtensionFilter("password lib file...", "*.vault"));
        {
            Path path = Config.getLastDir();
            if (path != null && Files.isDirectory(path)) file.setInitialDirectory(path.toFile());
        }
        File select = file.showOpenDialog(main);
        if (select == null) return;
        if(nowTable != null) nowTable.closeTable();
        try {
            String path = select.getPath();
            nowTable = new TableServiceImpl(path, ()->getPwd(false));
            Config.setLastDir(Path.of(path).getParent());
            this.tableName.setText(nowTable.getTableName());
            // show all the entries.
            showTable();
            // enable all the unvisited element.
            data.getItems().get(2).setDisable(false);// enable the addEntry
        } catch (Exception ex) {
            LOGGER.error("Exception", ex);
        }
    }

    /**
     * use window to collect the data.
     */
    @FXML
    public void addData(ActionEvent e) {
        FXMLLoader loader = new FXMLLoader(Main.class.getResource("comp/add_entry.fxml"), this.locale.getBundle());
        Window main = ((MenuItem) e.getSource()).getParentPopup().getOwnerWindow();

        InputEntry input = null;
        try {
            Stage stage = new Stage();
            stage.setScene(new Scene(loader.load()));
            stage.initOwner(main);
            stage.showAndWait();

            AddVC add = loader.getController();
            input = add.getInput();
            if (input == null) return;
            nowTable.addEntry(input);
        } catch (DerivedKeyExpiredException ex) {
            nowTable.addEntry(input);
        } catch (Exception ex) {
            LOGGER.error("Exception", ex);
        }
        showTable();
    }

    @FXML
    public void showInformation(ActionEvent ignored) {
        if(nowTable == null){
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setContentText(translate("warning.table.null"));
            alert.showAndWait();
            return;
        }
        Entry entry = list.getSelectionModel().getSelectedItem();
        String username = nowTable.decrypt(entry.user());
        String password = nowTable.decrypt(entry.password());
        if(username == null || password == null){
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setContentText(translate("warning.table.verify_fail"));
            alert.showAndWait();
            return;
        }
        viewUser.setVisible(true);
        viewPassword.setVisible(true);
        viewShowUser.setText(username);
        viewShowPassword.setText(password);

        HIDDEN.setCycleCount(1);
        HIDDEN.play();
    }

    @FXML
    public void removeEntry(ActionEvent ignored) {
        if (nowTable == null || nowTable.verifyFail()) return;
        Entry entry = list.getSelectionModel().getSelectedItem();
        if (nowTable.deleteEntry(entry.uuid())) {
            status.setText(translate("status.remove.success"));
        } else {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setContentText(locale.getBundle().getString("status.remove.fail"));
            alert.showAndWait();
            return;
        }
        list.getItems().remove(entry);
        list.refresh();
        hideView();
    }

    @FXML
    public void updateEntry(ActionEvent e) {
        if (nowTable == null || nowTable.verifyFail()) return;
        Stage stage = (Stage) ((Node) e.getSource()).getScene().getWindow();
        Entry old = list.getSelectionModel().getSelectedItem();
        if (old == null || !list.getItems().contains(old)) return;

        try {
            FXMLLoader loader = new FXMLLoader(Main.class.getResource("comp/update.fxml"), this.locale.getBundle());
            loader.setControllerFactory(param -> new UpdateVC(old.name(), old.url()));
            Stage updateStage = new Stage();
            updateStage.setScene(new Scene(loader.load()));
            updateStage.initOwner(stage);
            updateStage.setTitle(translate("title.update"));
            UpdateVC update = loader.getController();
            updateStage.showAndWait();

            InputEntry newEntry = update.getUpdate();// 还有Bug，目前是更新后view界面没刷新，导致空指针异常。已经改写Entry的equals方法，每次检查allEntry是否存在。
            boolean res = nowTable.updateEntry(old.uuid(), newEntry);
            if (res) {
                this.showTable();
                /*Entry updateEntry = null;
                for (Entry ele : nowTable.queryAll()) {
                    if (ele.uuid().equals(old.uuid())) updateEntry = ele;
                }
                if (updateEntry != null) {
                    this.select(null, null, updateEntry);
                } else this.hideView();*/
                this.hideView();
            } else {
                Alert alert = new Alert(Alert.AlertType.ERROR);
                alert.setContentText(translate("error.update.failed"));
                alert.showAndWait();
            }
        } catch (IOException ex) {
            LOGGER.error("IOException occurred.", ex);
        }
    }

    /**
     * Get password through the popup window.
     * @return password but nullable.
     */
    public byte[] getPwd(boolean verify) {
        try {
            FXMLLoader loader = new FXMLLoader(Main.class.getResource("comp/pwd_input.fxml"), this.locale.getBundle());
            loader.setControllerFactory(type -> {
                if (type == PasswordVC.class) {
                    return new PasswordVC(verify);
                }
                return null;
            });
            Stage stage = new Stage();
            stage.setScene(new Scene(loader.load()));
            stage.setTitle(verify ? translate("title.password.verify") : translate("title.password.input"));
            PasswordVC pvc = loader.getController();
            stage.showAndWait();

            return pvc.getPassword();
        } catch (Exception ex) {
            LOGGER.error("Exception", ex);
            throw new RuntimeException(ex);
        }
    }

    /**
     * Querying from the table or coping from the list{@code allEntry}.
     */
    private void showTable() {
        if (nowTable == null) return;
        List<Entry> res = nowTable.queryAll();

        list.getItems().clear();
        ObservableList<Entry> ol = list.getItems();
        ol.addAll(res);
        buildPinyinCache(res);
        list.refresh();
        searchField.setVisible(true);// enable the search field
    }

    private void buildPinyinCache(List<Entry> all) {
        pinyinCache.clear();
        for (Entry entry : all) {
            String name = entry.name();
            pinyinCache.put(entry.uuid(), new String[]{
                    PinyinUtil.toPinyin(name),
                    PinyinUtil.toPinyinInitials(name)
            });
        }
    }

    @Deprecated
    public static void alert(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error");
        alert.setContentText(message);
        alert.showAndWait();
    }

    /**
     * This method is invoked when {@code FXMLLoader#load} method is invoked.
     */
    @FXML
    public void initialize() {
        list.getSelectionModel().selectedItemProperty().addListener(this::select);
        this.searchField.setOnKeyReleased(e -> {
            if (nowTable == null) return;
            if (e.getCode().isLetterKey() || e.getCode().isDigitKey() || e.getCode() == KeyCode.SPACE || e.getCode() == KeyCode.BACK_SPACE) {
                SEARCH_DEBOUNCE.stop();
                SEARCH_DEBOUNCE.playFromStart();
            }
        });
        /*this.searchField.focusedProperty().addListener((observable, oldVal, newVal) -> {
            if(newVal){
                this.hideView();
            }
        });*/
        ButtonHoverAnim.install(buttonInfor, "#22c55e", "#16a34a");
        ButtonHoverAnim.install(buttonRemove, "#ef4444", "#dc2626");
        ButtonHoverAnim.install(buttonUpdate, "#f59e0b", "#d97706");
    }

    private void select(ObservableValue<? extends Entry> value, Entry oldVal, Entry newVal) {
        if (newVal != null) {
            // hide the user and password.
            viewUser.setVisible(false);
            viewPassword.setVisible(false);
            viewShowUser.setText("");
            viewShowPassword.setText("");

            viewName.setVisible(true);
            viewURL.setVisible(true);
            viewShowName.setText(newVal.name());
            viewShowURL.setText(newVal.url());

            buttonInfor.setVisible(true);// button
            buttonRemove.setVisible(true);
            buttonUpdate.setVisible(true);

            // status
            status.setText(String.format("%s: %s, %s: %s",
                    translate("status.create.time"), newVal.createTime(),
                    translate("status.update.time"), newVal.updateTime()
            ));
        }else this.hideView();
    }

    private void hideView() {
        HIDDEN.stop();
        viewName.setVisible(false);
        viewURL.setVisible(false);
        viewShowName.setText("");
        viewShowURL.setText("");
        viewUser.setVisible(false);
        viewPassword.setVisible(false);
        viewShowUser.setText("");
        viewShowPassword.setText("");
        buttonInfor.setVisible(false);
        buttonRemove.setVisible(false);
        buttonUpdate.setVisible(false);
    }
}
