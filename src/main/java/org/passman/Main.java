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
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import org.passman.model.DerivedKeyExpiredException;
import org.passman.model.Locales;
import org.passman.model.Table;
import org.passman.model.bean.Entry;
import org.passman.model.date.DateFormats;
import org.passman.util.ButtonHoverAnim;
import org.passman.util.PinyinUtil;
import org.passman.view.AddVC;
import org.passman.view.PasswordVC;
import org.passman.view.UpdateVC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Main page of the application.
 */
public class Main extends Application {
    private static Main main;
    private static final Logger LOGGER = LoggerFactory.getLogger("Main");
    // the default locale is Chinese.
    private Locales locale = Locales.ZH_CN;
    private Table nowTable = null;
    private Set<Entry> allEntry;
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

    private SimpleDateFormat showTime = DateFormats.getFirst();
    public final SimpleDateFormat DEFAULT_TIME = DateFormats.getFirst();
    private final Timeline HIDDEN = new Timeline(new KeyFrame(Duration.seconds(5), t->{
        viewUser.setVisible(false);
        viewPassword.setVisible(false);
        viewShowUser.setText("");
        viewShowPassword.setText("");
    }));
    private final Timeline SEARCH_DEBOUNCE = new Timeline(new KeyFrame(Duration.millis(100), t->{
        if(nowTable == null) return;
        String pattern = searchField.getText().trim().toLowerCase(Locale.ROOT);
        if(pattern.isEmpty()){
            showTable(false);
            return;
        }
        Set<Entry> merged = new LinkedHashSet<>(nowTable.queryByPrefix(pattern));
        for(Entry entry : allEntry){
            String[] pinyin = pinyinCache.get(entry.uuid());
            if(pinyin != null && (pinyin[0].contains(pattern) || pinyin[1].contains(pattern))){
                merged.add(entry);
            }
        }
        ObservableList<Entry> ol = list.getItems();
        ol.clear();
        ol.addAll(merged);
        list.refresh();
    }));

    public static Main getInstance(){
        return Main.main;
    }
    public static void main(String[] args) {
        try{
            Class.forName("org.passman.Config");
        }catch(ClassNotFoundException e){
            LOGGER.error("'Config' class is not found.");
        }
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
        stage.setOnCloseRequest(e-> Config.save());
    }
    /**
     * 对于这种 onAction绑定来说
     * 可见度必须是public/protected
     * 返回类型必须是void
     * 参数只能是void或者javafx.event.ActionEvent event
     */
    @FXML
    public void connect(ActionEvent e){
        //FXMLLoader loader = new FXMLLoader(Main.class.getResource("comp/connect_pop.fxml"), this.locale.getBundle());
        MenuItem item = (MenuItem) e.getSource();
        Window main = item.getParentPopup().getOwnerWindow();

        FileChooser file = new FileChooser();
        file.getExtensionFilters().add(new FileChooser.ExtensionFilter("password lib file...", "*.vault"));
        {
            Path path = Config.getLastDir();
            if(path != null && Files.isDirectory(path)) file.setInitialDirectory(path.toFile());
        }
        File select = file.showOpenDialog(main);
        if(select == null) return;
        try{
            String path = select.getPath();
            nowTable = new Table(path);
            Config.setLastDir(Path.of(path).getParent());
            this.tableName.setText(nowTable.getTableName());
            // show all the entries.
            showTable(true);
        }catch(Exception ex){
            LOGGER.error("Exception", ex);
        }
    }

    /**
     * use window to collect the data.
     */
    @FXML
    public void addData(ActionEvent e){
        FXMLLoader loader = new FXMLLoader(Main.class.getResource("comp/add_entry.fxml"), this.locale.getBundle());
        Window main = ((MenuItem) e.getSource()).getParentPopup().getOwnerWindow();

        Entry input = null;
        try{
            Stage stage = new Stage();
            stage.setScene(new Scene(loader.load()));
            stage.initOwner(main);
            stage.showAndWait();

            AddVC add = loader.getController();
            input = add.getInput();
            if(input == null) return;
            nowTable.add(input);
        }catch(DerivedKeyExpiredException ex){
            nowTable.add(input);
        }catch(Exception ex){
            LOGGER.error("Exception", ex);
        }
        showTable(true);
    }
    @FXML
    public void showInformation(ActionEvent e){
        Entry entry = list.getSelectionModel().getSelectedItem();
        byte[] username = nowTable.decrypt(entry.username());
        byte[] password = nowTable.decrypt(entry.password());
        viewUser.setVisible(true);
        viewPassword.setVisible(true);
        viewShowUser.setText(new String(username, StandardCharsets.UTF_8));
        viewShowPassword.setText(new String(password, StandardCharsets.UTF_8));

        HIDDEN.setCycleCount(1);
        HIDDEN.play();
    }
    @FXML
    public void removeEntry(ActionEvent e){
        if(nowTable == null) return;
        Entry entry = list.getSelectionModel().getSelectedItem();
        if(!nowTable.verify()) return;
        if(nowTable.delete(entry)){
            status.setText(locale.getBundle().getString("status.remove.success"));
        }else{
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setContentText(locale.getBundle().getString("status.remove.fail"));
            alert.showAndWait();
        }
        list.getItems().remove(entry);
        list.refresh();
    }
    @FXML
    public void updateEntry(ActionEvent e){
        if(nowTable == null) return;
        if(!nowTable.verify()) return;
        Stage stage = (Stage) ((Node) e.getSource()).getScene().getWindow();
        Entry old = list.getSelectionModel().getSelectedItem();
        if(old == null || !allEntry.contains(old)) return;

        try{
            FXMLLoader loader = new FXMLLoader(Main.class.getResource("comp/update.fxml"), this.locale.getBundle());
            loader.setControllerFactory(param -> new UpdateVC(old.name(), old.url()));
            Stage updateStage = new Stage();
            updateStage.setScene(new Scene(loader.load()));
            updateStage.initOwner(stage);
            updateStage.setTitle(this.translate("title.update"));
            updateStage.showAndWait();

            UpdateVC update = loader.getController();
            Entry newEntry = update.getUpdate();// TODO: 还有Bug，目前是更新后view界面没刷新，导致空指针异常。已经改写Entry的equals方法，每次检查allEntry是否存在。
            boolean res = nowTable.update(old, newEntry);
            if (res) {
                this.showTable(true);
                Entry updateEntry = null;
                for(Entry ele : allEntry){
                    if(ele.equals(newEntry)) updateEntry = ele;
                }
                if(updateEntry != null){
                    this.select(null, null, updateEntry);
                }else this.hideView();
            } else {
                Alert alert = new Alert(Alert.AlertType.ERROR);
                alert.setContentText(this.translate("error.update.failed"));
                alert.showAndWait();
            }
        }catch(IOException ex){
            LOGGER.error("IOException occurred.", ex);
        }
    }

    /**
     * Get password through the popup window.
     * @return password but nullable.
     */
    public byte[] getPwd(boolean verify){
        try{
            FXMLLoader loader = new FXMLLoader(Main.class.getResource("comp/pwd_input.fxml"), this.locale.getBundle());
            loader.setControllerFactory(type->{
                if(type == PasswordVC.class){
                    return new PasswordVC(verify);
                }
                return null;
            });
            Stage stage = new Stage();
            stage.setScene(new Scene(loader.load()));
            stage.setTitle(verify ? this.translate("title.password.verify") : this.translate("title.password.input"));
            stage.showAndWait();

            PasswordVC pvc = loader.getController();
            return pvc.getPassword();
        }catch(Exception ex){
            LOGGER.error("Exception", ex);
            throw new RuntimeException(ex);
        }
    }

    /**
     * Querying from the table or coping from the list{@code allEntry}.
     * @param recQuery if false then try to not query, if the {@code allEntry} is null then query.
     */
    private void showTable(boolean recQuery){
        if(nowTable == null) return;
        Collection<Entry> res;
        if(!recQuery){
            if(allEntry == null){
                res = nowTable.queryAll();
            }else res = List.copyOf(allEntry);
        }else res = nowTable.queryAll();

        list.getItems().clear();
        ObservableList<Entry> ol = list.getItems();
        ol.addAll(res);
        allEntry = new HashSet<>(res);
        buildPinyinCache();
        list.refresh();
        // enable all the unvisited element.
        data.getItems().get(1).setDisable(false);// enable the addEntry
        searchField.setVisible(true);// enable the search field
    }
    private void buildPinyinCache(){
        pinyinCache.clear();
        for(Entry entry : allEntry){
            String name = entry.name();
            pinyinCache.put(entry.uuid(), new String[]{
                    PinyinUtil.toPinyin(name),
                    PinyinUtil.toPinyinInitials(name)
            });
        }
    }
    @Deprecated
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
        return DateFormats.getFirst().format(new Date());
    }
    public void setShowTimeFormat(String format) throws IllegalArgumentException{
        this.showTime = new SimpleDateFormat(format);
    }
    public Date getTime(String date) throws ParseException{
        return this.showTime.parse(date);
    }

    /**
     * This method is invoked when {@code FXMLLoader#load} method is invoked.
     */
    @FXML
    public void initialize(){
        list.getSelectionModel().selectedItemProperty().addListener(this::select);
        this.searchField.setOnKeyReleased(e->{
            if(nowTable == null) return;
            if(e.getCode().isLetterKey() || e.getCode().isDigitKey() || e.getCode() == KeyCode.SPACE || e.getCode() == KeyCode.BACK_SPACE){
                SEARCH_DEBOUNCE.stop();
                SEARCH_DEBOUNCE.playFromStart();
            }
        });
        ButtonHoverAnim.install(buttonInfor, "#22c55e", "#16a34a");
        ButtonHoverAnim.install(buttonRemove, "#ef4444", "#dc2626");
        ButtonHoverAnim.install(buttonUpdate, "#f59e0b", "#d97706");
    }
    private void select(ObservableValue<? extends Entry> value, Entry oldVal, Entry newVal){
        if(newVal != null){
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
                    this.translate("status.create.time"), showTime.format(newVal.createTime()),
                    this.translate("status.update.time"), showTime.format(newVal.updateTime())
            ));
        }
    }
    private void hideView(){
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

    /**
     * Translating the key into the localized string by the {@code locale}
     * @param key international key
     * @return localized string
     * @throws IllegalArgumentException if the {@code key} is null or doesn't exist.
     */
    public String translate(String key) throws IllegalArgumentException{
        ResourceBundle bundle = this.locale.getBundle();
        if(key == null || !bundle.containsKey(key)) throw new IllegalArgumentException("The key doesn't exist.");
        return bundle.getString(key);
    }
}
