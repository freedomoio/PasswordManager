package org.passman;

import org.passman.model.Locales;

import org.passman.view.AppView;

/**
 * Controller层，负责调控。
 * 从Controller层出发开始构建体系
 */
public class Controller {
    private static Controller controller;
    public static void main(String[] args) {
        controller = new Controller();
        AppView.launchByController(args);// 开始构建 View层
    }
    public static Controller getInstance(){
        return Controller.controller;
    }
    // 默认是中文配置
    private Locales locale = Locales.ZH_CN;

    public void setLocale(Locales locale){
        this.locale = locale;
    }
    public Locales getLocale(){
        return this.locale;
    }
}
