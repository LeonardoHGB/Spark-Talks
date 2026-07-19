/**
 * Copyright (C) 2004-2011 Jive Software. All rights reserved.
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * http://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.jivesoftware.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.security.KeyManagementException;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.Principal;
import java.security.UnrecoverableKeyException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import javax.net.ssl.SSLContext;
import javax.security.auth.Subject;
import javax.security.auth.callback.Callback;
import javax.security.auth.callback.CallbackHandler;
import javax.security.auth.callback.NameCallback;
import javax.security.auth.callback.PasswordCallback;
import javax.security.auth.login.Configuration;
import javax.security.auth.login.LoginContext;
import javax.security.auth.login.LoginException;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JPopupMenu;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

import org.jivesoftware.AccountCreationWizard;
import org.jivesoftware.MainWindow;
import org.jivesoftware.Spark;
import org.jivesoftware.resource.Default;
import org.jivesoftware.resource.Res;
import org.jivesoftware.resource.SparkRes;
import org.jivesoftware.smack.AbstractXMPPConnection;
import org.jivesoftware.smack.ConnectionConfiguration;
import org.jivesoftware.smack.ReconnectionManager;
import org.jivesoftware.smack.SASLAuthentication;
import org.jivesoftware.smack.SmackConfiguration;
import org.jivesoftware.smack.SmackException;
import org.jivesoftware.smack.ConnectionConfiguration.DnssecMode;
import org.jivesoftware.smack.parsing.ExceptionLoggingCallback;
import org.jivesoftware.smack.proxy.ProxyInfo;
import org.jivesoftware.smack.sasl.javax.SASLExternalMechanism;
import org.jivesoftware.smack.sasl.javax.SASLGSSAPIMechanism;
import org.jivesoftware.smack.tcp.XMPPTCPConnection;
import org.jivesoftware.smack.tcp.XMPPTCPConnectionConfiguration;
import org.jivesoftware.smack.util.DNSUtil;
import org.jivesoftware.smack.util.TLSUtils;
import org.jivesoftware.smackx.carbons.CarbonManager;
import org.jivesoftware.smackx.chatstates.ChatStateManager;
import org.jivesoftware.smackx.iqregister.AccountManager;
import org.jivesoftware.spark.PluginManager;
import org.jivesoftware.spark.SessionManager;
import org.jivesoftware.spark.SparkManager;
import org.jivesoftware.spark.Workspace;
import org.jivesoftware.spark.component.MessageDialog;
import org.jivesoftware.spark.component.RolloverButton;
import org.jivesoftware.spark.sasl.SASLGSSAPIv3CompatMechanism;
import org.jivesoftware.spark.ui.login.GSSAPIConfiguration;
import org.jivesoftware.spark.ui.login.LoginSettingDialog;

import static java.awt.Color.WHITE;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.trimToEmpty;
import static org.apache.commons.lang3.StringUtils.trimToNull;
import static org.jivesoftware.XmppProviders.PROVIDERS_A;
import static org.jivesoftware.spark.util.StringUtils.modifyWildcards;
import static org.jivesoftware.sparkimpl.certificates.SparkSSLContextCreator.Options.BOTH;
import static org.jivesoftware.sparkimpl.certificates.SparkSSLContextCreator.Options.ONLY_SERVER_SIDE;

import org.jivesoftware.spark.util.BrowserLauncher;
import org.jivesoftware.spark.util.GraphicUtils;
import org.jivesoftware.spark.util.TaskEngine;
import org.jivesoftware.spark.util.log.Log;
import org.jivesoftware.sparkimpl.certificates.CertificateModel;
import org.jivesoftware.sparkimpl.certificates.SparkSSLContextCreator;
import org.jivesoftware.sparkimpl.certificates.SparkSSLSocketFactory;
import org.jivesoftware.sparkimpl.certificates.SparkTrustManager;
import org.jivesoftware.sparkimpl.certificates.UnrecognizedServerCertificatePanel;
import org.jivesoftware.sparkimpl.plugin.layout.LayoutSettings;
import org.jivesoftware.sparkimpl.plugin.layout.LayoutSettingsManager;
import org.jivesoftware.sparkimpl.plugin.manager.Enterprise;
import org.jivesoftware.sparkimpl.settings.JiveInfo;
import org.jivesoftware.sparkimpl.settings.local.LocalPreferences;
import org.jivesoftware.sparkimpl.settings.local.SettingsManager;
import org.jxmpp.jid.BareJid;
import org.jxmpp.jid.DomainBareJid;
import org.jxmpp.jid.EntityBareJid;
import org.jxmpp.jid.impl.JidCreate;
import org.jxmpp.jid.parts.Resourcepart;
import org.jxmpp.util.XmppStringUtils;
import org.minidns.dnsname.DnsName;

/**
 * Dialog to log in a user into the XMPP server.
 * The LoginDialog is used only for login in registered users into the XMPP server.
 * @author KeepToo
 */
public class LoginUIPanel extends javax.swing.JPanel implements KeyListener, FocusListener, CallbackHandler {
    private JFrame loginDialog;
    private final LocalPreferences localPref = SettingsManager.getLocalPreferences();
    private final ArrayList<String> _usernames = new ArrayList<>();
    private final RolloverButton otherUsers = new RolloverButton(SparkRes.getImageIcon(SparkRes.Icon.PANE_DOWN_ARROW_IMAGE));

    /**
     * Creates new form LoginWindow
     */
    public LoginUIPanel() {
        initComponents();
        //SPARK-2115 SPARK-2295 Allow account creation or password changes over an insecure (e.g. unencrypted) connections.
        AccountManager.sensitiveOperationOverInsecureConnectionDefault(true);
        init();
    }

    // Should be called only from the Event Dispatcher Thread.
    private void init() {
        // Most Swing components are not thread safe, and _must_ be executed on the Event Dispatcher Thread.
        if (SmackConfiguration.DEBUG && !EventQueue.isDispatchThread()) {
            throw new IllegalStateException("Must be called on the Event Dispatcher Thread (but was not)");
        }

        configureVisibility();

        lblProgress.setVisible(false);

        // Add KeyListener
        tfUsername.addKeyListener(this);
        tfPassword.addKeyListener(this);
        tfDomain.addKeyListener(this);

        tfPassword.addFocusListener(this);
        tfUsername.addFocusListener(this);
        tfDomain.addFocusListener(this);
        // autocomplete for popular XMPP domains
        installAutoComplete(tfDomain, PROVIDERS_A);

        // Add a clear button for username, password and domain fields
        tfUsername.putClientProperty("JTextField.showClearButton",true);
        tfDomain.putClientProperty("JTextField.showClearButton",true);
        tfPassword.putClientProperty("JTextField.showClearButton",true);
        //reset ui
        tfDomain.putClientProperty("JTextField.placeholderText", Res.getString("hint.login.domain"));
        tfPassword.putClientProperty("JTextField.placeholderText", Res.getString("hint.login.password"));
        tfUsername.putClientProperty("JTextField.placeholderText", Res.getString("hint.login.username"));

        otherUsers.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                getPopup().show(otherUsers, e.getX(), e.getY());
            }
        });

        // Set progress bar description
        lblProgress.setText(Res.getString("message.authenticating"));
        lblProgress.setVerticalTextPosition(JLabel.BOTTOM);
        lblProgress.setHorizontalTextPosition(JLabel.CENTER);
        lblProgress.setHorizontalAlignment(JLabel.CENTER);

        File file = new File(Spark.getSparkUserHome(), "/user/");
        File[] userprofiles = file.listFiles(File::isDirectory);
        userprofiles = userprofiles != null ? userprofiles : new File[]{};
        for (File f : userprofiles) {
            if (f.getName().contains("@")) {
                _usernames.add(f.getName());
            } else {
                Log.error("Profile contains wrong format: " + f.getAbsolutePath());
            }
        }
        // If users account > 1 then show account list button "otherUsers"
        if (_usernames.size() > 1) {
            tfUsername.putClientProperty("JTextField.trailingComponent", otherUsers);
        }
        // "Contas" link only makes sense when there are saved profiles to pick from
        btnAccounts.setVisible(!_usernames.isEmpty());
        // When user leaves the username field check if this is a JID and extract the domain
        tfUsername.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                String jidOrLocalpart = tfUsername.getText(); // get unescaped username field value
                if (jidOrLocalpart.contains("@")) {
                    String[] parts = jidOrLocalpart.split("@");
                    setUsername(parts[0]);
                    setServerName(parts[1]);
                }
            }
        });

        // Check Settings
        cbAutoLogin.setSelected(localPref.isAutoLogin());
        cbLoginInvisible.setSelected(localPref.isLoginAsInvisible());
        cbAnonymous.setSelected(localPref.isLoginAnonymously());
        useSSO(localPref.isSSOEnabled());
        setComponentsAvailable(true);

        loadCredentials();
    }

    private void loadCredentials() {
        // Handle arguments
        setUsername(Spark.getArgumentValue("username"));
        setPassword(Spark.getArgumentValue("password"));
        setServerName(Spark.getArgumentValue("server"));
        if (validateDialog()) {
            TaskEngine.getInstance().submit(this::login);
            return;
        }

        // Load previous login and username
        setUsername(localPref.getLastUsername());
        setServerName(localPref.getServer());
        cbSavePassword.setSelected(localPref.isSavePassword());
        if (localPref.isSavePassword()) {
            String encryptedPassword = localPref.getPasswordForUser(getBareJid());
            setPassword(encryptedPassword);
        }
        // If autologin then sign in with the last time credentials
        if (validateDialog() && cbAutoLogin.isSelected()) {
            TaskEngine.getInstance().submit(this::login);
            return;
        }

        // Pre-populate server domain
        if (isBlank(getServerName())) {
            String lockedDownURL = Default.getString(Default.HOST_NAME);
            if (!isBlank(lockedDownURL)) {
                setServerName(lockedDownURL);
            } else {
                // Pick the computer's domain from Active Directory. XMPP domain may be there or on its subdomain.
                String userDnsDomain = System.getenv("USERDNSDOMAIN");
                if (!isBlank(userDnsDomain)) {
                    setServerName(userDnsDomain);
                }
            }
        }
        // Pre-populate username from OS user
        if (isBlank(getUsername())) {
            String osUsername = System.getProperty("user.name");
            if (!isBlank(osUsername)) {
                setUsername(osUsername);
            }
        }
    }

    // Should be called only from the Event Dispatcher Thread.
    private void configureVisibility() {
        // Most Swing components are not thread safe, and _must_ be executed on the Event Dispatcher Thread.
        if (SmackConfiguration.DEBUG && !EventQueue.isDispatchThread()) {
            throw new IllegalStateException("Must be called on the Event Dispatcher Thread (but was not)");
        }

        if (Default.getBoolean(Default.HIDE_SAVE_PASSWORD_AND_AUTO_LOGIN) || !localPref.isPswdAutologin()) {
            cbAutoLogin.setVisible(false);
            cbSavePassword.setVisible(false);
        }
        // Add option to hide "Login as invisible" selection on the login screen
        if (Default.getBoolean(Default.HIDE_LOGIN_AS_INVISIBLE) || !localPref.isInvisibleLogin()) {
            cbLoginInvisible.setVisible(false);
        }

        // Add option to hide "Login anonymously" selection on the login screen
        if (Default.getBoolean(Default.HIDE_LOGIN_ANONYMOUSLY) || !localPref.isAnonymousLogin()) {
            cbAnonymous.setVisible(false);
        }

        if (Default.getBoolean(Default.ACCOUNT_DISABLED) || !localPref.isAccountsReg()) {
            pnlRegister.setVisible(false);
        }

        if (!Default.getBoolean(Default.PASSWORD_RESET_ENABLED)) {
            btnReset.setVisible(false);
        }

        if (Default.getBoolean(Default.ADVANCED_DISABLED) || !localPref.isAdvancedConfig()) {
            btnAdvanced.setVisible(false);
        }
    }

    // ---- STalks login: visual "Spark Login v2" (bases/login-base) ----
    private static final Color CARD_BG       = new Color(0x1b1e27);
    private static final Color INPUT_BG      = new Color(0x12141b);
    private static final Color TITLE_FG      = new Color(0xf9fafb);
    private static final Color SUBTITLE_FG   = new Color(0x9aa0ac);
    private static final Color LABEL_FG      = new Color(0xb4bac6);
    private static final Color INPUT_FG      = new Color(0xe5e7eb);
    private static final Color CHECK_FG      = new Color(0xcdd2dc);
    private static final Color ACCENT        = new Color(0x3b82f6);
    private static final Color LINK_FG       = new Color(0x60a5fa);
    private static final Color LINK_HOVER_FG = new Color(0x93c5fd);

    private static final String FONT_NAME = "Segoe UI";
    private static final int FORM_W = 472;

    private static final String FIELD_STYLE =
        "arc: 12; borderWidth: 1; borderColor: #0b0d13; disabledBorderColor: #0b0d13;" +
        " focusedBorderColor: #3b82f6; focusWidth: 0; innerFocusWidth: 0;" +
        " background: #12141b; disabledBackground: #161a24; foreground: #e5e7eb; placeholderForeground: #4b5563;";
    private static final String BUTTON_STYLE =
        "arc: 12; borderWidth: 0; focusWidth: 0; innerFocusWidth: 0;" +
        " background: #3b82f6; foreground: #ffffff; hoverBackground: #4f8ff7; pressedBackground: #2f6fe0;" +
        " disabledBackground: #283350; disabledText: #7d8698;";
    private static final String CHECK_STYLE =
        "icon.arc: 4; icon.background: #12141b; icon.borderColor: #3a4051; icon.hoverBorderColor: #4b5563;" +
        " icon.focusedBorderColor: #3b82f6; icon.selectedBackground: #3b82f6; icon.hoverSelectedBackground: #4f8ff7;" +
        " icon.selectedBorderColor: #3b82f6; icon.checkmarkColor: #ffffff; icon.focusWidth: 0;";

    private static Font font(int style, int size) {
        return new Font(FONT_NAME, style, size);
    }

    private void initComponents() {
        tfUsername = new JTextField();
        tfDomain = new JTextField();
        tfPassword = new JPasswordField();
        cbSavePassword = new JCheckBox("Salvar senha");
        cbAutoLogin = new JCheckBox("Login automático");
        cbLoginInvisible = new JCheckBox("Entrar como invisível");
        cbAnonymous = new JCheckBox("Entrar anonimamente");
        btnLogin = new JButton("Conectar");
        btnSignUp = new JButton("Registre-se");
        btnAdvanced = new JButton("Avançado");
        btnReset = new JButton("Esqueceu sua senha?");
        btnAccounts = new JButton("Contas");

        setLayout(new GridBagLayout());
        setBackground(CARD_BG);

        JPanel card = new JPanel(new GridBagLayout());
        card.setOpaque(false);
        card.setBorder(new EmptyBorder(36, 36, 36, 36));

        // ----- Form column -----
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);

        JLabel lblTitle = new JLabel("Bem-vindo de volta!", SwingConstants.CENTER);
        lblTitle.setForeground(TITLE_FG);
        lblTitle.setFont(font(Font.BOLD, 24));

        JLabel lblSubtitle = new JLabel("Que bom te ver de novo no Spark!", SwingConstants.CENTER);
        lblSubtitle.setForeground(SUBTITLE_FG);
        lblSubtitle.setFont(font(Font.PLAIN, 15));

        rowUsername = fieldRow("USUÁRIO", tfUsername);
        rowServer = fieldRow("SERVIDOR", tfDomain);
        rowPassword = fieldRow("SENHA", tfPassword);
        tfPassword.putClientProperty("FlatLaf.style", FIELD_STYLE + " showRevealButton: true;");
        tfUsername.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent evt) {
                tfUsernameMousePressed(evt);
            }
        });

        styleAsLink(btnReset, LINK_FG, LINK_HOVER_FG, 13, true);
        btnReset.addActionListener(this::btnResetActionPerformed);

        styleCheckBox(cbSavePassword);
        styleCheckBox(cbAutoLogin);
        cbSavePassword.addActionListener(this::cbSavePasswordActionPerformed);
        cbAutoLogin.addActionListener(this::cbAutoLoginActionPerformed);
        cbAnonymous.addActionListener(this::cbAnonymousActionPerformed);

        JPanel checks = new JPanel(new GridBagLayout());
        checks.setOpaque(false);
        GridBagConstraints ck = new GridBagConstraints();
        ck.anchor = GridBagConstraints.WEST;
        ck.gridx = 0;
        ck.gridy = 0;
        checks.add(cbSavePassword, ck);
        ck = new GridBagConstraints();
        ck.anchor = GridBagConstraints.WEST;
        ck.gridx = 1;
        ck.gridy = 0;
        ck.insets = new Insets(0, 22, 0, 0);
        checks.add(cbAutoLogin, ck);
        ck = new GridBagConstraints();
        ck.gridx = 2;
        ck.gridy = 0;
        ck.weightx = 1;
        ck.fill = GridBagConstraints.HORIZONTAL;
        checks.add(Box.createHorizontalGlue(), ck);

        btnLogin.setFont(font(Font.BOLD, 15));
        btnLogin.setBackground(ACCENT);
        btnLogin.setForeground(WHITE);
        btnLogin.setEnabled(false);
        btnLogin.setFocusPainted(false);
        btnLogin.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnLogin.setPreferredSize(new Dimension(FORM_W, 46));
        btnLogin.putClientProperty("FlatLaf.style", BUTTON_STYLE);
        btnLogin.addActionListener(this::btnLoginActionPerformed);

        // "Registre-se", "Contas" e "Avançado" foram removidos da tela; os componentes continuam
        // existindo (nunca adicionados ao layout) porque a lógica de login/SSO os referencia.
        btnSignUp.addActionListener(this::btnCreateAccountActionPerformed);
        btnAdvanced.addActionListener(this::btnAdvancedActionPerformed);
        pnlRegister = new JPanel();

        lblProgress.setIcon(new javax.swing.ImageIcon(getClass().getResource("/images/ripple.gif")));
        lblProgress.setForeground(SUBTITLE_FG);
        lblProgress.setFont(font(Font.PLAIN, 13));
        lblProgress.setHorizontalAlignment(SwingConstants.CENTER);
        lblProgress.setHorizontalTextPosition(SwingConstants.CENTER);
        lblProgress.setVerticalTextPosition(SwingConstants.BOTTOM);
        lblProgress.setRequestFocusEnabled(false);

        int y = 0;
        form.add(lblTitle, formRow(y++, 0, GridBagConstraints.HORIZONTAL, GridBagConstraints.CENTER));
        form.add(lblSubtitle, formRow(y++, 6, GridBagConstraints.HORIZONTAL, GridBagConstraints.CENTER));
        form.add(rowUsername, formRow(y++, 22, GridBagConstraints.HORIZONTAL, GridBagConstraints.WEST));
        form.add(rowServer, formRow(y++, 16, GridBagConstraints.HORIZONTAL, GridBagConstraints.WEST));
        form.add(rowPassword, formRow(y++, 16, GridBagConstraints.HORIZONTAL, GridBagConstraints.WEST));
        form.add(btnReset, formRow(y++, 7, GridBagConstraints.NONE, GridBagConstraints.WEST));
        form.add(checks, formRow(y++, 16, GridBagConstraints.HORIZONTAL, GridBagConstraints.WEST));
        form.add(btnLogin, formRow(y++, 22, GridBagConstraints.HORIZONTAL, GridBagConstraints.CENTER));
        form.add(lblProgress, formRow(y, 10, GridBagConstraints.NONE, GridBagConstraints.CENTER));

        // ----- QR column -----
        JPanel qrCol = new JPanel(new GridBagLayout());
        qrCol.setOpaque(false);

        JLabel qrTitle = new JLabel("Entrar com código QR", SwingConstants.CENTER);
        qrTitle.setForeground(TITLE_FG);
        qrTitle.setFont(font(Font.BOLD, 19));

        JLabel qrText = new JLabel(
            "<html><div style='text-align:center;width:200px'>Escaneie com o <font color='#cdd2dc'><b>app Spark Mobile</b></font>" +
            " para entrar instantaneamente.</div></html>", SwingConstants.CENTER);
        qrText.setForeground(SUBTITLE_FG);
        qrText.setFont(font(Font.PLAIN, 13));

        GridBagConstraints qc = new GridBagConstraints();
        qc.gridx = 0;
        qc.gridy = 0;
        qrCol.add(new QrCodePanel(), qc);
        qc = new GridBagConstraints();
        qc.gridx = 0;
        qc.gridy = 1;
        qc.insets = new Insets(16, 0, 0, 0);
        qrCol.add(qrTitle, qc);
        qc = new GridBagConstraints();
        qc.gridx = 0;
        qc.gridy = 2;
        qc.insets = new Insets(6, 0, 0, 0);
        qrCol.add(qrText, qc);

        GridBagConstraints cc = new GridBagConstraints();
        cc.gridx = 0;
        cc.gridy = 0;
        card.add(form, cc);
        cc = new GridBagConstraints();
        cc.gridx = 1;
        cc.gridy = 0;
        cc.insets = new Insets(0, 36, 0, 0);
        card.add(qrCol, cc);

        add(card, new GridBagConstraints());
    }

    private static GridBagConstraints formRow(int gridy, int topInset, int fill, int anchor) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = gridy;
        c.weightx = 1;
        c.fill = fill;
        c.anchor = anchor;
        c.insets = new Insets(topInset, 0, 0, 0);
        return c;
    }

    /** Small bold field label ("USUÁRIO") followed by the accent-colored asterisk. */
    private static JPanel fieldLabel(String text) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        p.setOpaque(false);
        JLabel name = new JLabel(text);
        name.setForeground(LABEL_FG);
        name.setFont(font(Font.BOLD, 12).deriveFont(Map.of(TextAttribute.TRACKING, 0.04f)));
        JLabel star = new JLabel(" *");
        star.setForeground(ACCENT);
        star.setFont(font(Font.BOLD, 12));
        p.add(name);
        p.add(star);
        return p;
    }

    private static JPanel fieldRow(String label, JTextField field) {
        JPanel row = new JPanel(new BorderLayout(0, 7));
        row.setOpaque(false);
        row.add(fieldLabel(label), BorderLayout.NORTH);
        field.setPreferredSize(new Dimension(FORM_W, 44));
        field.setFont(font(Font.PLAIN, 15));
        field.setBackground(INPUT_BG);
        field.setForeground(INPUT_FG);
        field.setCaretColor(INPUT_FG);
        field.putClientProperty("FlatLaf.style", FIELD_STYLE);
        row.add(field, BorderLayout.CENTER);
        return row;
    }

    private static void styleCheckBox(JCheckBox cb) {
        cb.setOpaque(false);
        cb.setForeground(CHECK_FG);
        cb.setFont(font(Font.PLAIN, 13));
        cb.setFocusPainted(false);
        cb.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        cb.putClientProperty("FlatLaf.style", CHECK_STYLE);
    }

    private static void styleAsLink(AbstractButton b, Color base, Color hover, int size, boolean bold) {
        b.setFont(font(bold ? Font.BOLD : Font.PLAIN, size));
        b.setForeground(base);
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setOpaque(false);
        b.setBorder(BorderFactory.createEmptyBorder());
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (b.isEnabled()) {
                    b.setForeground(hover);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                b.setForeground(base);
            }
        });
    }

    /**
     * Decorative pseudo-QR ("Entrar com código QR" panel). Reproduces the deterministic
     * 13x13 pattern of the mock: three finder squares plus LCG-seeded noise.
     */
    private static final class QrCodePanel extends JComponent {
        private static final int SIZE = 176, PAD = 12, N = 13;
        private final boolean[][] dark = new boolean[N][N];

        QrCodePanel() {
            setPreferredSize(new Dimension(SIZE, SIZE));
            setMinimumSize(new Dimension(SIZE, SIZE));
            long seed = 7;
            for (int r = 0; r < N; r++) {
                for (int c = 0; c < N; c++) {
                    Boolean finder = finderModule(r, c);
                    if (finder != null) {
                        dark[r][c] = finder;
                    } else {
                        seed = (seed * 1103515245L + 12345L) % 2147483648L;
                        dark[r][c] = seed / 2147483648.0 > 0.52;
                    }
                }
            }
        }

        private static Boolean finderModule(int r, int c) {
            int[][] zones = {{0, 0}, {0, N - 5}, {N - 5, 0}};
            for (int[] z : zones) {
                if (r >= z[0] && r < z[0] + 5 && c >= z[1] && c < z[1] + 5) {
                    int rr = r - z[0], cc = c - z[1];
                    return rr == 0 || rr == 4 || cc == 0 || cc == 4 || (rr == 2 && cc == 2);
                }
            }
            return null;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(WHITE);
            g2.fill(new RoundRectangle2D.Float(0, 0, SIZE, SIZE, 16, 16));
            float cell = (SIZE - 2f * PAD) / N;
            g2.setColor(INPUT_BG);
            for (int r = 0; r < N; r++) {
                for (int c = 0; c < N; c++) {
                    if (dark[r][c]) {
                        g2.fill(new Rectangle2D.Float(PAD + c * cell + 0.5f, PAD + r * cell + 0.5f, cell - 1f, cell - 1f));
                    }
                }
            }
            g2.dispose();
        }
    }

    private void btnLoginActionPerformed(ActionEvent evt) {//GEN-FIRST:event_btnLoginActionPerformed
        TaskEngine.getInstance().submit(this::login);
    }//GEN-LAST:event_btnLoginActionPerformed

    private void btnCreateAccountActionPerformed(ActionEvent evt) {//GEN-FIRST:event_btnCreateAccountActionPerformed
        // pre-fill the user domain from the login page i.e. if it already tried to login
        DomainBareJid xmppDomain = JidCreate.domainBareFromOrNull(getServerName());
        startAccountRegistrationWizard(xmppDomain);
    }//GEN-LAST:event_btnCreateAccountActionPerformed

    public void startAccountRegistrationWizard(DomainBareJid xmppDomain) {
        AccountCreationWizard createAccountPanel = new AccountCreationWizard();
        createAccountPanel.setServer(xmppDomain);
        createAccountPanel.invoke(loginDialog);
        if (createAccountPanel.isRegistered()) {
            setUsername(createAccountPanel.getUsernameWithoutEscape());
            setPassword(createAccountPanel.getPassword());
            setServerName(createAccountPanel.getServer());
            validateDialog();
            btnLoginActionPerformed(null);
        }
    }//GEN-LAST:event_btnCreateAccountActionPerformed

    private void btnAdvancedActionPerformed(ActionEvent evt) {//GEN-FIRST:event_btnAdvancedActionPerformed
        final LoginSettingDialog loginSettingsDialog = new LoginSettingDialog();
        loginSettingsDialog.invoke(loginDialog);
        useSSO(localPref.isSSOEnabled());
    }//GEN-LAST:event_btnAdvancedActionPerformed


    private void cbSavePasswordActionPerformed(ActionEvent evt) {//GEN-FIRST:event_cbSavePasswordActionPerformed
        cbAutoLogin.setEnabled(cbSavePassword.isSelected());
        if (!cbSavePassword.isSelected()) {
            cbAutoLogin.setSelected(false);
        }
    }//GEN-LAST:event_cbSavePasswordActionPerformed

    private void cbAutoLoginActionPerformed(ActionEvent evt) {//GEN-FIRST:event_cbAutoLoginActionPerformed
        if ((cbAutoLogin.isSelected() && (!localPref.isSSOEnabled()))) {
            cbSavePassword.setSelected(true);
        }
    }//GEN-LAST:event_cbAutoLoginActionPerformed

    private void cbAnonymousActionPerformed(ActionEvent evt) {//GEN-FIRST:event_cbAnonymousActionPerformed
        tfUsername.setEnabled(!cbAnonymous.isSelected());
        tfPassword.setEnabled(!cbAnonymous.isSelected());
        validateDialog();
    }//GEN-LAST:event_cbAnonymousActionPerformed

    private void tfUsernameMousePressed(MouseEvent evt) {//GEN-FIRST:event_tfUsernameMousePressed
        if (SwingUtilities.isRightMouseButton(evt)) {
            getPopup().show(tfUsername, evt.getX(), evt.getY());
        }
    }//GEN-LAST:event_tfUsernameMousePressed

    private void btnResetActionPerformed(ActionEvent evt) {//GEN-FIRST:event_btnResetActionPerformed
        BrowserLauncher.openURL(Default.getString(Default.PASSWORD_RESET_URL));
    }//GEN-LAST:event_btnResetActionPerformed


    private JButton btnAdvanced;
    private JButton btnSignUp;
    private JButton btnLogin;
    private JButton btnReset;
    private JButton btnAccounts;
    private JCheckBox cbAnonymous;
    private JCheckBox cbAutoLogin;
    private JCheckBox cbLoginInvisible;
    private JCheckBox cbSavePassword;
    public final JLabel lblProgress = new JLabel();
    private JPanel pnlRegister;
    private JPanel rowUsername;
    private JPanel rowServer;
    private JPanel rowPassword;
    private JTextField tfDomain;
    private JPasswordField tfPassword;
    private JTextField tfUsername;

    /**
     * Invokes the LoginDialog to be visible.
     */
    public void invoke() {
        // Before creating any connections. Update proxy if needed.
        updateProxyConfig();
        loginDialog = new JFrame(JiveInfo.getName());

        // Construct Dialog
        EventQueue.invokeLater(() -> {
            loginDialog.setIconImage(SparkManager.getApplicationImage().getImage());
            loginDialog.setContentPane(this);
            loginDialog.pack();
            loginDialog.setMinimumSize(loginDialog.getSize());
            // Center dialog on screen
            GraphicUtils.centerWindowOnScreen(loginDialog);

            // Show dialog
            loginDialog.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    // If the user quits, just shut down the application.
                    System.exit(0);
                }
            });
            if (!isBlank(getUsername())) {
                tfPassword.requestFocus();
            }

            if (!localPref.isStartedHidden() || !localPref.isAutoLogin()) {
                // Make dialog top most.
                loginDialog.setVisible(true);
            }
        });
    }

    protected void afterLogin() {
        Log.debug("Performing post-login tasks");
        // The Event Dispatcher Thread should only be used for fast tasks. The tasks in this method potentially are not.
        if (SmackConfiguration.DEBUG && EventQueue.isDispatchThread()) {
            throw new IllegalStateException("Must NOT be called on the Event Dispatcher Thread (but was)");
        }
        // Make certain Enterprise features persist across future logins
        persistEnterprise();
        // Load plugins before Workspace initialization to avoid any UI delays during plugin rendering, but after
        // Enterprise initialization, which can pull in additional plugin configuration (eg: blacklist).
        PluginManager.getInstance().loadPlugins();
        Log.debug("Finished post-login tasks");
    }

    protected XMPPTCPConnectionConfiguration retrieveConnectionConfiguration() {
        String loginUsername = getUsername();
        String loginServer = getServerName();
        String loginPassword = getPassword();
        ConnectionConfiguration.SecurityMode securityMode = localPref.getSecurityMode();
        boolean useDirectTls = localPref.isDirectTls();
        boolean hostAndPortConfigured = localPref.isHostAndPortConfigured();
        int port = localPref.getXmppPort();
        int checkForPort = loginServer.indexOf(":");
        if (checkForPort != -1) {
            if (checkForPort != loginServer.length() - 2) { // : at end of string, so no port
                String portString = loginServer.substring(checkForPort + 1);
                // Set new port.
                port = Integer.parseInt(portString);
            }
            // strip the port from loginServer hostname
            loginServer = loginServer.substring(0, checkForPort);
        }

        ProxyInfo proxyInfo = getProxyInfo();
        DomainBareJid xmppDomain = JidCreate.domainBareFromOrThrowUnchecked(loginServer);
        final XMPPTCPConnectionConfiguration.Builder builder = XMPPTCPConnectionConfiguration.builder()
                .setUsernameAndPassword(loginUsername, loginPassword)
                .setXmppDomain(xmppDomain)
                .setPort(port)
                .setSendPresence(false)
                .setCompressionEnabled(localPref.isCompressionEnabled())
                .setSecurityMode(securityMode);
        if (localPref.isDebuggerEnabled()) {
            builder.enableDefaultDebugger();
        }
        if (hostAndPortConfigured) {
            builder.setHost(localPref.getXmppHost());
        }
        if (proxyInfo != null) {
            builder.setProxyInfo(proxyInfo);
        }
        configureConnectionTls(builder, securityMode, useDirectTls, hostAndPortConfigured, loginServer);
        // SPARK-1747: Don't use the GSS-API SASL mechanism when SSO is disabled.
        SASLAuthentication.unregisterSASLMechanism(SASLGSSAPIMechanism.class.getName());
        SASLAuthentication.unregisterSASLMechanism(SASLGSSAPIv3CompatMechanism.class.getName());
        // Add the mechanism only when SSO is enabled (which allows us to register the correct one).
        if (localPref.isSSOEnabled()) {
            // SPARK-1740: Register a mechanism that's compatible with Smack 3, when requested.
            if (localPref.isSaslGssapiSmack3Compatible()) {
                // SPARK-1747: Don't use the GSSAPI mechanism when SSO is disabled.
                SASLAuthentication.registerSASLMechanism(new SASLGSSAPIv3CompatMechanism());
            } else {
                SASLAuthentication.registerSASLMechanism(new SASLGSSAPIMechanism());
            }
        }

        if (localPref.isLoginAnonymously() && !localPref.isSSOEnabled()) {
            //later login() is called without arguments
            builder.performSaslAnonymousAuthentication();
        }

//        if(!isBlank(localPref.getTrustStorePath())) {
//        	config.setTruststorePath(localPref.getTrustStorePath());
//        	config.setTruststorePassword(localPref.getTrustStorePassword());
//        }
        return builder.build();
    }

    private ProxyInfo getProxyInfo() {
        if (!localPref.isProxyEnabled()) {
            return null;
        }
        ProxyInfo.ProxyType pType = localPref.getProtocol().equals("SOCKS") ? ProxyInfo.ProxyType.SOCKS5 : ProxyInfo.ProxyType.HTTP;
        String pHost = trimToNull(localPref.getHost());
        int pPort = localPref.getPort();
        String pUser = trimToNull(localPref.getProxyUsername());
        String pPass = trimToNull(localPref.getProxyPassword());
        if (pHost != null && pPort != 0) {
            ProxyInfo proxyInfo = new ProxyInfo(pType, pHost, pPort, pUser, pPass);
            return proxyInfo;
        }
        Log.error("No proxy info found but proxy type is enabled!");
        return null;
    }

    private void configureConnectionTls(XMPPTCPConnectionConfiguration.Builder builder, ConnectionConfiguration.SecurityMode securityMode, boolean useDirectTls, boolean hostPortConfigured, String serverName) {
        if (securityMode != ConnectionConfiguration.SecurityMode.disabled) {
            if (localPref.isDisableHostnameVerification()) {
                TLSUtils.disableHostnameVerificationForTlsCertificates(builder);
            }
            if (!useDirectTls) {
                // This use STARTTLS which starts initially plain connection to upgrade it to TLS.
                // It will use the same port as plain connections which is 5222.
                SparkSSLContextCreator.Options options = localPref.isAllowClientSideAuthentication() ? BOTH : ONLY_SERVER_SIDE;
                try {
                    SSLContext context = SparkSSLContextCreator.setUpContext(options);
                    builder.setSslContextFactory(() -> context);
                    builder.setSecurityMode(securityMode);
                    builder.setCustomX509TrustManager(new SparkTrustManager());
                } catch (NoSuchAlgorithmException | KeyManagementException | UnrecoverableKeyException | KeyStoreException | NoSuchProviderException e) {
                    Log.warning("Could not establish secured connection", e);
                }
            } else { // useDirectTls
                if (!hostPortConfigured) {
                    // SMACK does not support XEP-0368, and does not apply a port change, if the host is not changed too.
                    // Here, we force the host to be set (by doing a DNS lookup), and force the port to 5223 (which is the
                    // default Direct TLS port).
                    DnsName serverNameDnsName = DnsName.from(serverName);
                    List<InetAddress> resolvedAddresses = DNSUtil.getDNSResolver().lookupHostAddress(serverNameDnsName, null, DnssecMode.disabled);
                    if (resolvedAddresses.isEmpty()) {
                        throw new RuntimeException("Could not resolve " + serverNameDnsName);
                    }
                    builder.setHost(resolvedAddresses.get(0).getHostName());
                    builder.setPort(5223);
                }
                SparkSSLContextCreator.Options options = localPref.isAllowClientSideAuthentication() ? BOTH : ONLY_SERVER_SIDE;
                builder.setSocketFactory(new SparkSSLSocketFactory(options));
                // SMACK does not recognize a Direct TLS socket as being secure, which will cause a failure when
                // the 'required' Security Mode is defined. Here, we work around this by replacing that security mode with an
                // 'if-possible' setting.
                builder.setSecurityMode(ConnectionConfiguration.SecurityMode.ifpossible);
            }
            SASLAuthentication.registerSASLMechanism(new SASLExternalMechanism());
        }
    }

    /**
     * Returns the username the user defined.
     *
     * Should be called only from the Event Dispatcher Thread.
     */
    private String getUsername() {
        return XmppStringUtils.escapeLocalpart(tfUsername.getText().trim());
    }

    private void setUsername(String username) {
        tfUsername.setText(trimToEmpty(XmppStringUtils.unescapeLocalpart(username)));
    }


    /**
     * Returns the resulting bareJID from username and server
     *
     * Should be called only from the Event Dispatcher Thread.
     */
    private String getBareJid() {
        return getUsername() + "@" + getServerName();
    }

    /**
     * Returns the password specified by the user.
     *
     * Should be called only from the Event Dispatcher Thread.
     */
    private String getPassword() {
        return new String(tfPassword.getPassword()).trim();
    }

    private void setPassword(String password) {
        tfPassword.setText(trimToEmpty(password));
    }

    /**
     * Returns the server name specified by the user.
     *
     * Should be called only from the Event Dispatcher Thread.
     */
    private String getServerName() {
        return tfDomain.getText().trim();
    }

    private void setServerName(String xmppDomain) {
        tfDomain.setText(trimToEmpty(xmppDomain));
    }

    /**
     * Completes the typed prefix with the first matching option, selecting the appended part
     * so it is replaced when the user keeps typing. Replaces the SwingX AutoCompleteDecorator.
     */
    private static void installAutoComplete(JTextField field, List<String> options) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                // Only complete when typing at the end of the field.
                if (e.getOffset() + e.getLength() != field.getDocument().getLength()) {
                    return;
                }
                final String prefix = field.getText();
                if (prefix.isEmpty() || field.getSelectionStart() != field.getSelectionEnd()) {
                    return;
                }
                for (final String option : options) {
                    if (option.length() > prefix.length() && option.regionMatches(true, 0, prefix, 0, prefix.length())) {
                        SwingUtilities.invokeLater(() -> {
                            field.setText(option);
                            field.setCaretPosition(option.length());
                            field.moveCaretPosition(prefix.length());
                        });
                        break;
                    }
                }
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
    }


    private JPopupMenu getPopup() {
        JPopupMenu popup = new JPopupMenu();
        for (final String key : _usernames) {
            JMenuItem menu = new JMenuItem(key);
            BareJid jid = JidCreate.bareFromOrNull(key);
            if (jid == null) {
                continue;
            }
            final String username = jid.getLocalpartOrNull().toString();
            final String host = jid.getDomain().toString();
            menu.addActionListener(e -> {
                setUsername(username);
                setServerName(host);
                String passwordForUser = localPref.getPasswordForUser(getBareJid());
                setPassword(passwordForUser);
                // if the account had a password stored, then we should save it again
                if (!isBlank(passwordForUser)) {
                    cbSavePassword.setSelected(true);
                }
                validateDialog();
            });
            popup.add(menu);
        }
        return popup;
    }

    /**
     * KeyListener implementation.
     */
    @Override
    public void keyTyped(KeyEvent e) {
        if (e.getKeyChar() == KeyEvent.VK_ENTER)
            if (btnLogin.isEnabled()) {
                TaskEngine.getInstance().submit(this::login);
            }
    }

    @Override
    public void keyPressed(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.VK_RIGHT && otherUsers.isShowing()
                && ((JTextField) e.getSource()).getCaretPosition() == ((JTextField) e.getSource()).getText().length()) {
            getPopup().show(otherUsers, 0, 0);
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        validateDialog();
    }

    /**
     * Checks the users input and enables/disables the login button depending on
     * state.
     *
     * Should be called only from the Event Dispatcher Thread.
     */
    private boolean validateDialog() {
        // Most Swing components are not thread safe, and _must_ be executed on the Event Dispatcher Thread.
        if (SmackConfiguration.DEBUG && !EventQueue.isDispatchThread()) {
            throw new IllegalStateException("Must be called on the Event Dispatcher Thread (but was not)");
        }
        boolean loginIsPossible = !isBlank(getServerName())
            && (!isBlank(getUsername()) || cbAnonymous.isSelected())
            && (!isBlank(getPassword()) || localPref.isSSOEnabled());
        btnLogin.setEnabled(loginIsPossible);
        return loginIsPossible;
    }

    @Override
    public void focusGained(FocusEvent e) {
        Object o = e.getSource();
        if (o instanceof JTextComponent) {
            ((JTextComponent) o).selectAll();
        }
    }

    @Override
    public void focusLost(FocusEvent e) {
    }

    /**
     * Enables/Disables the editable components in the login screen.
     *
     * Should be called only from the Event Dispatcher Thread.
     *
     * @param available true to enable components, otherwise false to disable.
     */
    private void setComponentsAvailable(boolean available)
    {
        // Most Swing components are not thread safe, and _must_ be executed on the Event Dispatcher Thread.
        if (SmackConfiguration.DEBUG && !EventQueue.isDispatchThread()) {
            throw new IllegalStateException("Must be called on the Event Dispatcher Thread (but was not)");
        }

        cbSavePassword.setEnabled(available);
        cbAutoLogin.setEnabled(available);
        cbLoginInvisible.setEnabled(available);
        cbAnonymous.setEnabled(available);
        btnAdvanced.setEnabled(available);
        btnSignUp.setEnabled(available);
        btnAccounts.setEnabled(available);

        // Need to set both editable and enabled for best behavior.
        tfUsername.setEditable(available);
        tfUsername.setEnabled(available && !cbAnonymous.isSelected());

        tfPassword.setEditable(available);
        tfPassword.setEnabled(available && !cbAnonymous.isSelected());

        boolean domainEditable = !Default.getBoolean(Default.HOST_NAME_CHANGE_DISABLED) && localPref.isHostNameChange();
        tfDomain.setEditable(available && domainEditable);
        tfDomain.setEnabled(available && domainEditable);

        if (available) {
            // Reapply focus to password field
            tfPassword.requestFocus();
        }
    }

    /**
     * Displays the progress bar.
     *
     * Should be called only from the Event Dispatcher Thread.
     *
     * @param visible true to display progress bar, false to hide it.
     */
    private void setProgressBarVisible(boolean visible) {
        // Most Swing components are not thread safe, and _must_ be executed on the Event Dispatcher Thread.
        if (SmackConfiguration.DEBUG && !EventQueue.isDispatchThread()) {
            throw new IllegalStateException("Must be called on the Event Dispatcher Thread (but was not)");
        }

        lblProgress.setVisible(visible);
    }

    public void useSSO(boolean use) {
        if (use) {
            rowUsername.setVisible(true);
            rowPassword.setVisible(false);
            cbSavePassword.setVisible(false);
            cbSavePassword.setSelected(false);
            rowServer.setVisible(true);
            cbAutoLogin.setVisible(true);
            cbLoginInvisible.setVisible(true);
            cbAnonymous.setVisible(false);

            System.setProperty("java.security.krb5.debug", String.valueOf(Log.isDebugEnabled()));
            System.setProperty("sun.security.krb5.debug", String.valueOf(Log.isDebugEnabled()));

            String ssoMethod = localPref.getSSOMethod();
            System.setProperty("javax.security.auth.useSubjectCredsOnly", "false");
            GSSAPIConfiguration config = new GSSAPIConfiguration(ssoMethod.equals("file"));
            Configuration.setConfiguration(config);

            String princName = localPref.getLastUsername();
            String princRealm = null;
            try {
                LoginContext lc = new LoginContext("com.sun.security.jgss.krb5.initiate");
                lc.login();
                Subject mySubject = lc.getSubject();
                for (Principal p : mySubject.getPrincipals()) {
                    //TODO: check if principal is a kerberos principal first...
                    String name = p.getName();
                    int indexOne = name.indexOf("@");
                    if (indexOne != -1) {
                        princName = name.substring(0, indexOne);
                        princRealm = name.substring(indexOne + 1);
                    }
                }
            } catch (LoginException le) {
                Log.debug(le.getMessage());
            }

            String ssoKdc;
            switch (ssoMethod) {
                case "dns":
                    if (princRealm != null) { //princRealm is null if we got a LoginException above.
                        ssoKdc = getDnsKdc(princRealm);
                        System.setProperty("java.security.krb5.realm", princRealm);
                        System.setProperty("java.security.krb5.kdc", ssoKdc);
                    }
                    break;
                case "manual":
                    princRealm = localPref.getSSORealm();
                    ssoKdc = localPref.getSSOKDC();
                    System.setProperty("java.security.krb5.realm", princRealm);
                    System.setProperty("java.security.krb5.kdc", ssoKdc);
                    break;
                case "file":
                default:
                    //Assume "file" method.  We don't have to do anything special,
                    //java takes care of it for us. Unset the props if they are set
                    System.clearProperty("java.security.krb5.realm");
                    System.clearProperty("java.security.krb5.kdc");
                    break;
            }

            String userName = localPref.getLastUsername();
            setUsername(!isBlank(userName) ? userName : princName);
        } else {
            cbAutoLogin.setVisible(true);
            rowUsername.setVisible(true);
            rowPassword.setVisible(true);
            cbSavePassword.setVisible(true);
            rowServer.setVisible(true);
            cbLoginInvisible.setVisible(true);
            cbAnonymous.setVisible(true);

            Configuration.setConfiguration(null);
        }
        // Re-apply the enterprise/preference based hiding that the branches above may have undone.
        configureVisibility();
    }

    /**
     * Login to the specified server using username, password, and workgroup.
     * Handles error representation as well as logging.
     *
     * Should _not_ be called from the Event Dispatcher Thread.
     */
    private void login() {
        Log.debug("Start login");
        if (localPref.isDebuggerEnabled()) {
            SmackConfiguration.DEBUG = true;
        }

        // The Event Dispatcher Thread should only be used for fast tasks. Network IO is not one of those.
        if (SmackConfiguration.DEBUG && EventQueue.isDispatchThread()) {
            throw new IllegalStateException("Must NOT be called on the Event Dispatcher Thread (but was)");
        }

        SmackConfiguration.setDefaultReplyTimeout(localPref.getTimeOut() * 1000);

        // Persist information
        String username = getUsername();
        String serverName = getServerName();
        //FIXME sometimes when the auto login enabled the
        if (isBlank(username) || isBlank(serverName)) {
            Log.error("No Username or Server");
            loginDialog.setVisible(true);
            String errorMessage = "No Username or Server. Available props are " + localPref;
            MessageDialog.showErrorDialog(loginDialog, errorMessage, null);
            return;
        }
        EntityBareJid bareJid = JidCreate.entityBareFromOrNull(getBareJid());
        String password = getPassword();

        localPref.setLastUsername(username);
        // Check to see if the password should be saved or cleared from file.
        localPref.setPasswordForUser(bareJid, cbSavePassword.isSelected() ? password : null);
        localPref.setSavePassword(cbSavePassword.isSelected());
        localPref.setAutoLogin(cbAutoLogin.isSelected());
        localPref.setServer(serverName);
        localPref.setLoginAsInvisible(cbLoginInvisible.isSelected());
        localPref.setLoginAnonymously(cbAnonymous.isSelected());

        try {
            EventQueue.invokeAndWait(() -> {
                setComponentsAvailable(false);
                setProgressBarVisible(true);
            });
        } catch (InterruptedException | InvocationTargetException e) {
            Log.error("Exception while modifying UI components during login.", e);
            return;
        }

        try {
            // TODO: SPARK-2140 - add support to Spark for stream management. Challenges expected around reconnection logic!
            XMPPTCPConnection.setUseStreamManagementDefault(false);
            AbstractXMPPConnection connection = new XMPPTCPConnection(retrieveConnectionConfiguration());
            connection.setParsingExceptionCallback(new ExceptionLoggingCallback());

            connection.connect();

            if (localPref.isLoginAnonymously() && !localPref.isSSOEnabled()) {
                // ConnectionConfiguration.performSaslAnonymousAuthentication() used earlier in connection configuration builder,
                // so now we can just login()
                connection.login();
            } else {
                String resource = localPref.getResource();
                if (Default.getBoolean(Default.USE_HOSTNAME_AS_RESOURCE) || localPref.isUseHostnameAsResource()) {
                    try {
                        resource = InetAddress.getLocalHost().getHostName();
                    } catch (UnknownHostException e) {
                        Log.warning("Cannot set hostname as resource - unable to retrieve hostname.", e);
                    }
                } else if (Default.getBoolean(Default.USE_VERSION_AS_RESOURCE) || localPref.isUseVersionAsResource()) {
                    resource = JiveInfo.getName() + " " + JiveInfo.getVersion();
                }
                
                localPref.setResource(resource);
                Resourcepart resourcepart = Resourcepart.from(modifyWildcards(resource).trim());
                connection.login(username, password, resourcepart);
            }
            Log.debug("Logged in!");

            final SessionManager sessionManager = SparkManager.getSessionManager();
            sessionManager.setServerAddress(connection.getXMPPServiceDomain());
            sessionManager.initializeSession(connection, username, password);
            sessionManager.setJID(connection.getUser());

            final ReconnectionManager reconnectionManager = ReconnectionManager.getInstanceFor(connection);
            reconnectionManager.setFixedDelay(localPref.getReconnectDelay());
            reconnectionManager.setReconnectionPolicy(ReconnectionManager.ReconnectionPolicy.FIXED_DELAY);
            reconnectionManager.enableAutomaticReconnection();

            final CarbonManager carbonManager = CarbonManager.getInstanceFor(connection);
            if (carbonManager.isSupportedByServer()) {
                carbonManager.enableCarbons();
            }
            // Initialize chat state notification mechanism in smack
            ChatStateManager.getInstance(connection);
        } catch (Exception xee) {
            Log.error("Exception in Login:", xee);
            final String errorMessage;
            if (localPref.isSSOEnabled()) {
                errorMessage = Res.getString("title.advanced.connection.sso.unable");
            } else if (xee.getMessage() != null && xee.getMessage().contains("not-authorized")) {
                errorMessage = Res.getString("message.invalid.username.password");
            } else if (xee.getMessage() != null && (xee.getMessage().contains("java.net.UnknownHostException:") || xee.getMessage().contains("Network is unreachable") || xee.getMessage().contains("java.net.ConnectException: Connection refused:"))) {
                errorMessage = Res.getString("message.server.unavailable");
            } else if (xee.getMessage() != null && xee.getMessage().contains("Hostname verification of certificate failed")) {
                errorMessage = Res.getString("message.cert.hostname.verification.failed");
            } else if (xee.getMessage() != null && xee.getMessage().contains("unable to find valid certification path to requested target")) {
                errorMessage = Res.getString("message.cert.verification.failed");
            } else if (xee.getMessage() != null && xee.getMessage().contains("StanzaError: conflict")) {
                errorMessage = Res.getString("label.conflict.error");
            } else if (xee instanceof SmackException) {
                errorMessage = xee.getLocalizedMessage();
            } else {
                errorMessage = Res.getString("message.unrecoverable.error");
            }

            EventQueue.invokeLater(() -> {
                setEnabled(true);
                setComponentsAvailable(true);
                setProgressBarVisible(false);
                // Show error dialog
                loginDialog.setVisible(true);
                    if (xee.getMessage() != null && xee.getMessage().contains("Self Signed certificate")) {
                        // Handle specific case: if server certificate is self-signed, but self-signed certs are not allowed, show a popup allowing the user to override.
                        // Prompt user if they'd like to add the failed chain to the trust store.
                        final Object[] options = {
                            Res.getString("yes"),
                            Res.getString("no")
                        };

                        final int userChoice = JOptionPane.showOptionDialog(this,
                                Res.getString("dialog.certificate.ask.allow.self-signed"),
                                Res.getString("title.certificate"),
                                JOptionPane.YES_NO_OPTION,
                                JOptionPane.WARNING_MESSAGE,
                                null,
                                options,
                                options[1]);

                        if (userChoice == JOptionPane.YES_OPTION) {
                            // Toggle the preference.
                            localPref.setAcceptSelfSigned(true);
                            // Attempt to login again.
                            TaskEngine.getInstance().submit(this::login);
                        }
                    } else {
                        final X509Certificate[] lastFailedChain = SparkTrustManager.getLastFailedChain();
                        final SparkTrustManager sparkTrustManager = (SparkTrustManager) SparkTrustManager.getTrustManagerList()[0];
                        // Handle specific case: if path validation failed because of an unrecognized CA, show popup allowing the user to add the certificate.
                        if (lastFailedChain != null && ((xee.getMessage() != null && xee.getMessage().contains("Certificate not in the TrustStore")) || !sparkTrustManager.containsTrustAnchorFor(lastFailedChain))) {
                            // Prompt user if they'd like to add the failed chain to the trust store.
                            final CertificateModel certModel = new CertificateModel(lastFailedChain[0]);
                            final Object[] options = {
                                Res.getString("yes"),
                                Res.getString("no")
                            };

                            final int userChoice = JOptionPane.showOptionDialog(this,
                                    new UnrecognizedServerCertificatePanel(certModel),
                                    Res.getString("title.certificate"),
                                    JOptionPane.YES_NO_OPTION,
                                    JOptionPane.WARNING_MESSAGE,
                                    null,
                                    options,
                                    options[1]);

                            if (userChoice == JOptionPane.YES_OPTION) {
                                // Add the certificate chain to the truststore.
                                sparkTrustManager.addChain(lastFailedChain);
                                // Attempt to login again.
                                TaskEngine.getInstance().submit(this::login);
                            }
                        } else {
                            // For anything else, show a generic error dialog.
                            MessageDialog.showErrorDialog(loginDialog, errorMessage, xee);
                        }
                    }
            });
        }

        afterLogin();

        EventQueue.invokeLater(()-> {
            lblProgress.setText(Res.getString("message.connecting.please.wait"));
            // Startup Spark
            startSpark();
        });
    }

    @Override
    public void handle(Callback[] callbacks) throws IOException {
        for (Callback callback : callbacks) {
            if (callback instanceof NameCallback) {
                NameCallback ncb = (NameCallback) callback;
                ncb.setName(getUsername());
            } else if (callback instanceof PasswordCallback) {
                PasswordCallback pcb = (PasswordCallback) callback;
                pcb.setPassword(getPassword().toCharArray());
            } else {
                Log.error("Unknown callback requested: " + callback.getClass().getSimpleName());
            }
        }
    }

    /**
     * Initializes Spark's main window.
     *
     * Should only be called from the Event Dispatcher Thread
     */
    private void startSpark() {
        Log.debug("Starting Spark's main window.");
        // Most Swing components are not thread safe, and _must_ be executed on the Event Dispatcher Thread.
        if (SmackConfiguration.DEBUG && !EventQueue.isDispatchThread()) {
            throw new IllegalStateException("Must be called on the Event Dispatcher Thread (but was not)");
        }
        // Invoke the MainWindow.
        try {
            final MainWindow mainWindow = MainWindow.getInstance();
            // Creates the Spark  Workspace and add to MainWindow
            Workspace workspace = Workspace.getInstance();
            LayoutSettings settings = LayoutSettingsManager.getLayoutSettings();
            LocalPreferences pref = SettingsManager.getLocalPreferences();
            if (pref.isDockingEnabled()) {
                JSplitPane splitPane = mainWindow.getSplitPane();
                workspace.getCardPanel().setMinimumSize(null);
                splitPane.setLeftComponent(workspace.getCardPanel());
                SparkManager.getChatManager().getChatContainer().setMinimumSize(null);
                splitPane.setRightComponent(SparkManager.getChatManager().getChatContainer());
                int dividerLoc = settings.getSplitPaneDividerLocation();
                if (dividerLoc == -1) {
                    dividerLoc = 240;
                }
                mainWindow.getSplitPane().setDividerLocation(dividerLoc);
                mainWindow.getContentPane().add(splitPane, BorderLayout.CENTER);
            } else {
                mainWindow.getContentPane().add(workspace.getCardPanel(), BorderLayout.CENTER);
            }

            final Rectangle mainWindowBounds = settings.getMainWindowBounds();
            if (mainWindowBounds == null || mainWindowBounds.width <= 0 || mainWindowBounds.height <= 0) {
                // Use Default size
                mainWindow.setSize(500, 520);
                // Center Window on Screen
                GraphicUtils.centerWindowOnScreen(mainWindow);
            } else {
                mainWindow.setBounds(mainWindowBounds);
            }

            if (loginDialog != null) {
                if (loginDialog.isVisible()) {
                    mainWindow.setVisible(true);
                }
                loginDialog.dispose();
            }
            // Build the layout in the workspace
            workspace.buildLayout();

            // STalks: show the modern (Discord-style) workspace in the existing card layout.
            // The classic contact list is still built above (plugins/lifecycle) and remains available
            // as another card; this only changes which card is visible.
            try {
                org.jivesoftware.spark.ui.stalks.STalksWorkspace stalksWorkspace = new org.jivesoftware.spark.ui.stalks.STalksWorkspace();
                workspace.getCardPanel().add("STALKS_WORKSPACE", stalksWorkspace);
                workspace.changeCardLayout("STALKS_WORKSPACE");
            } catch (Exception e) {
                Log.error("Unable to load the STalks workspace; falling back to the classic contact list.", e);
            }

            Log.debug("Finished starting Spark's main window.");
        } catch (Exception e) {
            Log.error("An exception occurred while trying to open Spark's main window.", e);
        }
    }

    /**
     * Updates System properties with Proxy configuration.
     */
    private void updateProxyConfig() {
        if (!isBlank(Default.getString(Default.PROXY_PORT)) && !isBlank(Default.getString(Default.PROXY_HOST))) {
            String port = Default.getString(Default.PROXY_PORT);
            String host = Default.getString(Default.PROXY_HOST);
            System.setProperty("socksProxyHost", host);
            System.setProperty("socksProxyPort", port);
            return;
        }

        boolean proxyEnabled = localPref.isProxyEnabled();
        if (proxyEnabled) {
            String host = localPref.getHost();
            String port = String.valueOf(localPref.getPort());
            String username = localPref.getProxyUsername();
            String password = localPref.getProxyPassword();
            String protocol = localPref.getProtocol();
            if (protocol.equals("SOCKS")) {
                System.setProperty("socksProxyHost", host);
                System.setProperty("socksProxyPort", port);
                if (!isBlank(username) && !isBlank(password)) {
                    System.setProperty("java.net.socks.username", username);
                    System.setProperty("java.net.socks.password", password);
                }
            } else {
                System.setProperty("http.proxyHost", host);
                System.setProperty("http.proxyPort", port);
                System.setProperty("https.proxyHost", host);
                System.setProperty("https.proxyPort", port);
                if (!isBlank(username) && !isBlank(password)) {
                    System.setProperty("http.proxyUser", username);
                    System.setProperty("http.proxyPassword", password);
                }
            }
        }
    }

    /**
     * Use DNS to lookup a KDC
     *
     * @param realm The realm to look up
     * @return the KDC hostname
     */
    private String getDnsKdc(String realm) {
        //Assumption: the KDC will be found with the SRV record
        // _kerberos._udp.$realm
        try {
            Hashtable<String, String> env = new Hashtable<>();
            env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
            DirContext context = new InitialDirContext(env);
            Attributes dnsLookup = context.getAttributes("_kerberos._udp." + realm, new String[]{"SRV"});

            ArrayList<Integer> priorities = new ArrayList<>();
            HashMap<Integer, List<String>> records = new HashMap<>();
            for (Enumeration<?> e = dnsLookup.getAll(); e.hasMoreElements();) {
                Attribute record = (Attribute) e.nextElement();
                for (Enumeration<?> e2 = record.getAll(); e2.hasMoreElements();) {
                    String sRecord = (String) e2.nextElement();
                    String[] sRecParts = sRecord.split(" ");
                    Integer pri = Integer.valueOf(sRecParts[0]);
                    if (priorities.contains(pri)) {
                        List<String> recs = records.get(pri);
                        if (recs == null) {
                            recs = new ArrayList<>();
                        }
                        recs.add(sRecord);
                    } else {
                        priorities.add(pri);
                        List<String> recs = new ArrayList<>();
                        recs.add(sRecord);
                        records.put(pri, recs);
                    }
                }
            }
            Collections.sort(priorities);
            List<String> l = records.get(priorities.get(0));
            String toprec = l.get(0);
            String[] sRecParts = toprec.split(" ");
            return sRecParts[3];
        } catch (NamingException e) {
            return "";
        }
    }

    private void persistEnterprise() {
        new Enterprise();
        //Check that the ClientControl plugin Openfire is installed on the server.
        if(Enterprise.isSparkManagerInstalled()){
            localPref.setAccountsReg(Enterprise.containsFeature(Enterprise.ACCOUNTS_REG_FEATURE));
            localPref.setAdvancedConfig(Enterprise.containsFeature(Enterprise.ADVANCED_CONFIG_FEATURE));
            localPref.setHostNameChange(Enterprise.containsFeature(Enterprise.HOST_NAME_FEATURE));
            localPref.setInvisibleLogin(Enterprise.containsFeature(Enterprise.INVISIBLE_LOGIN_FEATURE));
            localPref.setAnonymousLogin(Enterprise.containsFeature(Enterprise.ANONYMOUS_LOGIN_FEATURE));
            localPref.setPswdAutologin(Enterprise.containsFeature(Enterprise.SAVE_PASSWORD_FEATURE));
            if (Enterprise.containsFeature(Enterprise.HOSTNAME_AS_RESOURCE_FEATURE) != Enterprise.containsFeature(Enterprise.VERSION_AS_RESOURCE_FEATURE)) {
                localPref.setUseHostnameAsResource(Enterprise.containsFeature(Enterprise.HOSTNAME_AS_RESOURCE_FEATURE));
                localPref.setUseVersionAsResource(Enterprise.containsFeature(Enterprise.VERSION_AS_RESOURCE_FEATURE));
            }
            localPref.setFileTransferIbbOnly(Enterprise.containsFeature(Enterprise.IBB_FEATURE));
        }
    }

}
