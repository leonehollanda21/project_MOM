import javax.swing.*;
import javax.swing.event.*;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.Date;

public class Sensor extends JFrame {

    private static final String[] TIPOS    = {"Temperatura", "Umidade", "Velocidade"};
    private static final String[] UNIDADES = {"°C",          "%",        "km/h"};
    private static final String[] TOPICOS  = {"temperatura", "umidade",  "velocidade"};
    private static final String[] EMOJIS   = {"🌡️",         "💧",       "💨"};
    private static final Color[]  CORES    = {
        new Color(248, 113, 113),
        new Color(78,  205, 196),
        new Color(69,  183, 209)
    };

    private static final double[] SLIDER_MAX = {150.0, 100.0, 300.0};

    private static final double[] DEF_MIN = {  0.0, 0.0,   0.0};
    private static final double[] DEF_MAX = {100.0, 100.0, 200.0};

    private int    tipoIndex   = 0;
    private String sensorId    = "sensor_01";
    private double valorAtual  = 25.0;
    private double limiteMin   = 0.0;
    private double limiteMax   = 100.0;
    private String ultimoAlerta = "NORMAL";

    private boolean atualizando = false;

    private Socket       socket;
    private PrintWriter  saida;
    private boolean      conectado = false;

    private JLabel     lblTitulo, lblValorGrande, lblAlerta, lblStatus;
    private JSlider    slider;
    private JSpinner   spinValor, spinMin, spinMax;
    private JTextPane  logPane;
    private StyledDocument logDoc;
    private JButton    btnConectar, btnPublicar;

    public Sensor() {
        super("🔬 Sensor IoT — MOM");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(640, 720);
        setMinimumSize(new Dimension(520, 620));
        setLocationRelativeTo(null);
        getContentPane().setBackground(Broker.C_BG);
        setLayout(new BorderLayout());

        add(construirCabecalho(), BorderLayout.NORTH);

        JScrollPane scroll = new JScrollPane(construirCorpo());
        scroll.setBackground(Broker.C_BG);
        scroll.getViewport().setBackground(Broker.C_BG);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);

        setVisible(true);
    }

    private JPanel construirCabecalho() {
        JPanel hdr = new JPanel();
        hdr.setBackground(Broker.C_PANEL);
        hdr.setLayout(new BoxLayout(hdr, BoxLayout.Y_AXIS));
        hdr.setBorder(BorderFactory.createEmptyBorder(14, 20, 14, 20));

        lblTitulo = new JLabel(EMOJIS[0] + "  SENSOR — Temperatura", JLabel.CENTER);
        lblTitulo.setFont(new Font("Segoe UI", Font.BOLD, 20));
        lblTitulo.setForeground(CORES[0]);
        lblTitulo.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel sub = new JLabel("IoT Sensor Network  ·  Middleware Orientado a Mensagens",
                                JLabel.CENTER);
        sub.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        sub.setForeground(Broker.C_MUTED);
        sub.setAlignmentX(Component.CENTER_ALIGNMENT);

        hdr.add(lblTitulo);
        hdr.add(Box.createVerticalStrut(4));
        hdr.add(sub);
        return hdr;
    }

    private JPanel construirCorpo() {
        JPanel corpo = new JPanel();
        corpo.setBackground(Broker.C_BG);
        corpo.setLayout(new BoxLayout(corpo, BoxLayout.Y_AXIS));
        corpo.setBorder(BorderFactory.createEmptyBorder(12, 20, 16, 20));

        corpo.add(secaoConfiguracao());
        corpo.add(Box.createVerticalStrut(10));
        corpo.add(secaoLeitura());
        corpo.add(Box.createVerticalStrut(10));
        corpo.add(secaoLimites());
        corpo.add(Box.createVerticalStrut(10));
        corpo.add(secaoLog());

        return corpo;
    }

    private JPanel secaoConfiguracao() {
        JPanel painel = painelSecao("⚙️  Configuração do Sensor");
        JPanel conteudo = new JPanel();
        conteudo.setBackground(Broker.C_PANEL);
        conteudo.setLayout(new BoxLayout(conteudo, BoxLayout.Y_AXIS));

        JPanel linha1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        linha1.setBackground(Broker.C_PANEL);

        linha1.add(rotulo("Tipo:"));
        JComboBox<String> cmbTipo = new JComboBox<>(TIPOS);
        cmbTipo.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        cmbTipo.setBackground(Broker.C_BG);
        cmbTipo.setForeground(Broker.C_TEXT);
        cmbTipo.setFocusable(false);
        cmbTipo.addActionListener(e -> trocarTipo(cmbTipo.getSelectedIndex()));
        linha1.add(cmbTipo);

        linha1.add(rotulo("  ID:"));
        JTextField txtId = Broker.campoEscuro("sensor_01", 10);
        txtId.addFocusListener(new FocusAdapter() {
            public void focusLost(FocusEvent e) { sensorId = txtId.getText().trim(); }
        });
        linha1.add(txtId);

        JPanel linha2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        linha2.setBackground(Broker.C_PANEL);

        linha2.add(rotulo("Host:"));
        JTextField txtHost = Broker.campoEscuro("localhost", 12);
        linha2.add(txtHost);

        linha2.add(rotulo("Porta:"));
        JTextField txtPorta = Broker.campoEscuro("5555", 6);
        linha2.add(txtPorta);

        btnConectar = Broker.botaoAcento("🔗  Conectar", Broker.C_ACCENT);
        btnConectar.addActionListener(e -> {
            sensorId = txtId.getText().trim();
            alternarConexao(txtHost.getText().trim(), txtPorta.getText().trim());
        });
        linha2.add(btnConectar);

        lblStatus = new JLabel("  ●  DESCONECTADO");
        lblStatus.setFont(new Font("Segoe UI", Font.BOLD, 10));
        lblStatus.setForeground(Broker.C_RED);
        linha2.add(lblStatus);

        conteudo.add(linha1);
        conteudo.add(linha2);
        painel.add(conteudo, BorderLayout.CENTER);
        return painel;
    }

    private JPanel secaoLeitura() {
        JPanel painel = painelSecao("📊  Leitura Atual");
        JPanel conteudo = new JPanel();
        conteudo.setBackground(Broker.C_PANEL);
        conteudo.setLayout(new BoxLayout(conteudo, BoxLayout.Y_AXIS));

        lblValorGrande = new JLabel("25.0 °C", JLabel.CENTER);
        lblValorGrande.setFont(new Font("Segoe UI", Font.BOLD, 52));
        lblValorGrande.setForeground(CORES[0]);
        lblValorGrande.setAlignmentX(Component.CENTER_ALIGNMENT);
        conteudo.add(lblValorGrande);

        lblAlerta = new JLabel("🟢  NORMAL", JLabel.CENTER);
        lblAlerta.setFont(new Font("Segoe UI", Font.BOLD, 13));
        lblAlerta.setForeground(Broker.C_GREEN);
        lblAlerta.setAlignmentX(Component.CENTER_ALIGNMENT);
        conteudo.add(lblAlerta);
        conteudo.add(Box.createVerticalStrut(10));

        slider = new JSlider(0, (int)(SLIDER_MAX[0] * 10), 250);
        slider.setBackground(Broker.C_PANEL);
        slider.setForeground(Broker.C_TEXT);
        slider.addChangeListener(e -> {
            if (!atualizando) {
                atualizando = true;
                valorAtual = slider.getValue() / 10.0;
                spinValor.setValue(valorAtual);
                atualizarDisplay();
                if (!slider.getValueIsAdjusting()) verificarEPublicar();
                atualizando = false;
            }
        });
        conteudo.add(slider);
        conteudo.add(Box.createVerticalStrut(6));

        JPanel linhaSpinner = new JPanel(new FlowLayout(FlowLayout.CENTER));
        linhaSpinner.setBackground(Broker.C_PANEL);
        linhaSpinner.add(rotulo("Valor:"));
        SpinnerNumberModel mdlValor = new SpinnerNumberModel(25.0, -999.0, 9999.0, 0.5);
        spinValor = new JSpinner(mdlValor);
        estilizarSpinner(spinValor);
        spinValor.addChangeListener(e -> {
            if (!atualizando) {
                atualizando = true;
                valorAtual = ((Number) spinValor.getValue()).doubleValue();
                int sv = (int)(valorAtual * 10);
                if (sv >= slider.getMinimum() && sv <= slider.getMaximum())
                    slider.setValue(sv);
                atualizarDisplay();
                verificarEPublicar();
                atualizando = false;
            }
        });
        linhaSpinner.add(spinValor);
        conteudo.add(linhaSpinner);
        conteudo.add(Box.createVerticalStrut(8));

        btnPublicar = Broker.botaoAcento("📡  Publicar Alerta Manualmente", Broker.C_ACCENT);
        btnPublicar.setEnabled(false);
        btnPublicar.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnPublicar.addActionListener(e -> publicarAlerta(detectarAlerta()));
        conteudo.add(btnPublicar);

        painel.add(conteudo, BorderLayout.CENTER);
        return painel;
    }

    private JPanel secaoLimites() {
        JPanel painel = painelSecao("⚠️  Limites de Alerta");
        JPanel linha = new JPanel(new FlowLayout(FlowLayout.CENTER, 20, 4));
        linha.setBackground(Broker.C_PANEL);

        linha.add(rotulo("Mínimo:"));
        spinMin = new JSpinner(new SpinnerNumberModel(0.0, -9999.0, 9999.0, 0.5));
        estilizarSpinner(spinMin);
        spinMin.addChangeListener(e -> {
            limiteMin = ((Number) spinMin.getValue()).doubleValue();
            atualizarDisplay();
        });
        linha.add(spinMin);

        linha.add(rotulo("Máximo:"));
        spinMax = new JSpinner(new SpinnerNumberModel(100.0, -9999.0, 9999.0, 0.5));
        estilizarSpinner(spinMax);
        spinMax.addChangeListener(e -> {
            limiteMax = ((Number) spinMax.getValue()).doubleValue();
            atualizarDisplay();
        });
        linha.add(spinMax);

        painel.add(linha, BorderLayout.CENTER);
        return painel;
    }

    private JPanel secaoLog() {
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.setBackground(Broker.C_BG);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 200));

        JLabel ttl = new JLabel("📋  Mensagens Enviadas");
        ttl.setFont(new Font("Segoe UI", Font.BOLD, 11));
        ttl.setForeground(Broker.C_TEXT);
        panel.add(ttl, BorderLayout.NORTH);

        logPane = new JTextPane();
        logPane.setBackground(Broker.C_PANEL);
        logPane.setFont(new Font("Courier New", Font.PLAIN, 10));
        logPane.setEditable(false);
        logDoc = logPane.getStyledDocument();

        JScrollPane scroll = new JScrollPane(logPane);
        scroll.setPreferredSize(new Dimension(0, 170));
        scroll.setBorder(BorderFactory.createLineBorder(Broker.C_BORDER));
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private void alternarConexao(String host, String portaStr) {
        if (!conectado) {

            int porta;
            try { porta = Integer.parseInt(portaStr); }
            catch (NumberFormatException e) { adicionarLog("⚠ Porta inválida.", Broker.C_RED); return; }

            try {

                socket   = new Socket(host, porta);
                saida    = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
                conectado = true;

                String topico  = TOPICOS[tipoIndex];
                String unidade = UNIDADES[tipoIndex];
                saida.println("REGISTER_SENSOR|" + sensorId + "|" + topico + "|" + unidade);

                Thread leitor = new Thread(() -> {
                    try (BufferedReader entrada = new BufferedReader(

                            new InputStreamReader(socket.getInputStream(), "UTF-8"))) {
                        String linha;
                        while ((linha = entrada.readLine()) != null) {
                            final String msg = linha;

                            SwingUtilities.invokeLater(() ->
                                adicionarLog("← " + msg, Broker.C_GREEN));
                        }
                    } catch (IOException e) {
                        if (conectado) {
                            conectado = false;
                            SwingUtilities.invokeLater(() -> {
                                lblStatus.setText("  ●  DESCONECTADO");
                                lblStatus.setForeground(Broker.C_RED);
                                btnConectar.setText("🔗  Conectar");
                                btnPublicar.setEnabled(false);
                            });
                        }
                    }
                });
                leitor.setDaemon(true);
                leitor.start();

                lblStatus.setText("  ●  CONECTADO");
                lblStatus.setForeground(Broker.C_GREEN);
                btnConectar.setText("🔌  Desconectar");
                btnPublicar.setEnabled(true);
                adicionarLog("✅ Conectado ao Broker " + host + ":" + porta
                           + " | ID: " + sensorId, Broker.C_GREEN);

            } catch (IOException e) {
                adicionarLog("⚠ Erro ao conectar: " + e.getMessage(), Broker.C_RED);
            }

        } else {

            try {

                if (saida != null) saida.println("UNREGISTER_SENSOR|" + sensorId);
                if (socket != null) socket.close();
            } catch (IOException e) {}
            conectado = false;
            lblStatus.setText("  ●  DESCONECTADO");
            lblStatus.setForeground(Broker.C_RED);
            btnConectar.setText("🔗  Conectar");
            btnPublicar.setEnabled(false);
            adicionarLog("🔌 Desconectado do Broker.", Broker.C_YELLOW);
        }
    }

    private void verificarEPublicar() {
        String alerta = detectarAlerta();
        if (!alerta.equals(ultimoAlerta)) {
            ultimoAlerta = alerta;
            if (conectado) publicarAlerta(alerta);
        }
        atualizarLabelAlerta(alerta);
    }

    private String detectarAlerta() {
        if (valorAtual > limiteMax) return "ALERTA_MAX";
        if (valorAtual < limiteMin) return "ALERTA_MIN";
        return "NORMAL";
    }

    private void publicarAlerta(String alerta) {
        if (!conectado || saida == null) return;
        String topico  = TOPICOS[tipoIndex];
        String unidade = UNIDADES[tipoIndex];

        String mensagem = "PUBLISH|" + sensorId + "|" + topico
                        + "|" + String.format("%.1f", valorAtual)
                        + "|" + unidade + "|" + alerta;
        saida.println(mensagem);
        adicionarLog("📡 Publicado → [" + topico + "] "
                   + String.format("%.1f", valorAtual) + unidade
                   + " (" + alerta + ")", CORES[tipoIndex]);
    }

    private void atualizarDisplay() {
        lblValorGrande.setText(String.format("%.1f %s", valorAtual, UNIDADES[tipoIndex]));
        lblValorGrande.setForeground(CORES[tipoIndex]);
        atualizarLabelAlerta(detectarAlerta());
    }

    private void atualizarLabelAlerta(String alerta) {
        switch (alerta) {
            case "ALERTA_MAX":
                lblAlerta.setText("🔴  ALERTA — VALOR MÁXIMO ATINGIDO!");
                lblAlerta.setForeground(Broker.C_RED);
                break;
            case "ALERTA_MIN":
                lblAlerta.setText("🔵  ALERTA — VALOR MÍNIMO ATINGIDO!");
                lblAlerta.setForeground(new Color(100, 149, 237));
                break;
            default:
                lblAlerta.setText("🟢  NORMAL");
                lblAlerta.setForeground(Broker.C_GREEN);
        }
    }

    private void trocarTipo(int indice) {
        tipoIndex = indice;
        lblTitulo.setText(EMOJIS[indice] + "  SENSOR — " + TIPOS[indice]);
        lblTitulo.setForeground(CORES[indice]);

        limiteMin = DEF_MIN[indice];
        limiteMax = DEF_MAX[indice];
        spinMin.setValue(limiteMin);
        spinMax.setValue(limiteMax);

        slider.setMaximum((int)(SLIDER_MAX[indice] * 10));
        atualizarDisplay();
    }

    private JLabel rotulo(String texto) {
        JLabel l = new JLabel(texto);
        l.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        l.setForeground(Broker.C_TEXT);
        return l;
    }

    private void estilizarSpinner(JSpinner sp) {
        sp.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        JSpinner.DefaultEditor ed = (JSpinner.DefaultEditor) sp.getEditor();
        ed.getTextField().setBackground(Broker.C_BG);
        ed.getTextField().setForeground(Broker.C_TEXT);
        ed.getTextField().setCaretColor(Broker.C_TEXT);
        ed.getTextField().setColumns(7);
    }

    private JPanel painelSecao(String titulo) {
        JPanel outer = new JPanel(new BorderLayout());
        outer.setBackground(Broker.C_PANEL);
        outer.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Broker.C_BORDER),
            BorderFactory.createEmptyBorder(10, 14, 12, 14)
        ));
        outer.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));

        JLabel ttl = new JLabel(titulo);
        ttl.setFont(new Font("Segoe UI", Font.BOLD, 11));
        ttl.setForeground(Broker.C_MUTED);
        ttl.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        outer.add(ttl, BorderLayout.NORTH);
        return outer;
    }

    void adicionarLog(String msg, Color cor) {
        SwingUtilities.invokeLater(() -> {
            try {
                SimpleAttributeSet attr = new SimpleAttributeSet();
                StyleConstants.setForeground(attr, cor);
                StyleConstants.setFontFamily(attr, "Courier New");
                StyleConstants.setFontSize(attr, 10);
                String hora = new SimpleDateFormat("HH:mm:ss").format(new Date());
                logDoc.insertString(logDoc.getLength(), "[" + hora + "] " + msg + "\n", attr);
                logPane.setCaretPosition(logDoc.getLength());
            } catch (BadLocationException ex) {}
        });
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception e) {}
        SwingUtilities.invokeLater(Sensor::new);
    }
}
