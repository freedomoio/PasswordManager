package org.passman.view;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.util.regex.Pattern;

import static org.passman.util.TranslationManager.*;

public class CreateVC {
    @FXML
    private TextField name;
    // invalid character：<>:"/\|?* and control character 0x00-0x1F
    private static final Pattern ILLEGAL_CHARS =
            Pattern.compile("[<>:\"/\\\\|?*\\x00-\\x1F]");

    // reserved name
    private static final Pattern RESERVED_NAMES =
            Pattern.compile("^(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(\\..*)?$",
                    Pattern.CASE_INSENSITIVE);
    @FXML
    public void close(ActionEvent e){
        String name = this.name.getText();
        String error = validate(name);
        if(error != null){
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setContentText(error);
            alert.showAndWait();
            return;
        }
        ((Stage) ((Node) e.getSource()).getScene().getWindow()).close();
    }
    public String getTableName(){
        return name.getText();
    }

    /**
     * @return null valid，otherwise the reason.
     */
    public static String validate(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return translate("error.create.null");
        }

        // 1. 非法字符
        if (ILLEGAL_CHARS.matcher(fileName).find()) {
            return translate("error.create.invalid_char");
        }

        // 2. 保留名
        if (RESERVED_NAMES.matcher(fileName).matches()) {
            return translate("error.create.reserved_name", fileName);
        }

        // 3. 结尾空格或点
        if (fileName.endsWith(".")) {
            return translate("error.create.end_with_point");
        }

        return null;  // valid
    }
}
