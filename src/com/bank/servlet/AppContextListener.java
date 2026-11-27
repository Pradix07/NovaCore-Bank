package com.bank.servlet;

import com.bank.dao.DBConnectionManager;
import com.bank.repository.DataStore;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import java.io.File;

/**
 * Initializes the SQLite JDBC DataStore when the web application starts in Tomcat.
 */
@WebListener
public class AppContextListener implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        ServletContext ctx = sce.getServletContext();
        String configuredPath = System.getProperty("novacore.db.path");
        if (configuredPath == null || configuredPath.trim().isEmpty()) {
            configuredPath = System.getenv("NOVACORE_DB_PATH");
        }
        if (configuredPath == null || configuredPath.trim().isEmpty()) {
            String param = ctx.getInitParameter("novacore.db.path");
            if (param != null && !param.trim().isEmpty()) {
                configuredPath = param.trim();
            }
        }

        if (configuredPath != null && !configuredPath.trim().isEmpty()) {
            File dbFile = new File(configuredPath.trim());
            if (dbFile.getParentFile() != null && !dbFile.getParentFile().exists()) {
                dbFile.getParentFile().mkdirs();
            }
            DBConnectionManager.getInstance().configure("jdbc:sqlite:" + dbFile.getAbsolutePath(), "", "");
        }

        DataStore.getInstance();
        ctx.log("NovaCore Bank Jakarta Servlet context initialized. JDBC URL: "
                + DBConnectionManager.getInstance().getJdbcUrl());
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        DataStore.getInstance().saveToFile();
    }
}
