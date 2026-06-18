import javax.swing.*;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;

public class Broker extends JFrame {

    static final Color C_BG      = new Color(15,  15,  26);
    static final Color C_PANEL   = new Color(26,  26,  46);
    static final Color C_ACCENT  = new Color(108, 99,  255);
    static final Color C_ACCENT2 = new Color(167, 139, 250);
    static final Color C_TEXT    = new Color(226, 232, 240);
    static final Color C_MUTED   = new Color(100, 116, 139);
    static final Color C_GREEN   = new Color(74,  222, 128);
    static final Color C_YELLOW  = new Color(250, 204, 21);
    static final Color C_RED     = new Color(248, 113, 113);
    static final Color C_BORDER  = new Color(45,  45,  78);

    static class ClienteConn {
        final PrintWriter saida;
        final String clienteId;
        ClienteConn(PrintWriter saida, String clienteId) {
            this.saida     = saida;
            this.clienteId = clienteId;
        }
    }

    private final Map<String, List<String>>     topicSensores    = new ConcurrentHashMap<>();

    private final Map<String, String>           topicUnidade     = new ConcurrentHashMap<>();

    private final Map<String, List<ClienteConn>> topicAssinantes = new ConcurrentHashMap<>();

    private final Map<String, PrintWriter>      sensorSaidas     = new ConcurrentHashMap<>();

    private final Map<String, PrintWriter>      clienteSaidas    = new ConcurrentHashMap<>();

    private volatile int contMensagens = 0;

    private JTextPane    logPane;
    private StyledDocument logDoc;
    private JLabel       statusLbl, lblSensores, lblClientes, lblTopicos, lblMsgs;
    private JTextField   hostField, portField;
    private JButton      btnIniciar, btnParar;
    private ServerSocket serverSocket;

    public Broker() {
        super("🌐 Broker MOM — IoT Middleware");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(920, 680);
        setMinimumSize(new Dimension(700, 500));
        setLocationRelativeTo(null);
        getContentPane().setBackground(C_BG);
        setLayout(new BorderLayout());

        add(construirCabecalho(), BorderLayout.NORTH);
        add(construirCentro(),    BorderLayout.CENTER);

        setVisible(true);

        new javax.swing.Timer(1000, e -> atualizarEstatisticas()).start();
    }

    private JPanel construirCabecalho() {
        JPanel hdr = new JPanel();
        hdr.setBackground(C_PANEL);
        hdr.setLayout(new BoxLayout(hdr, BoxLayout.Y_AXIS));
        hdr.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));

        JLabel titulo = new JLabel("🌐  BROKER — IoT MOM", JLabel.CENTER);
        titulo.setFont(new Font("Segoe UI", Font.BOLD, 22));
        titulo.setForeground(C_ACCENT2);
        titulo.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel sub = new JLabel(
            "Middleware Orientado a Mensagens  ·  Padrão Publish / Subscribe",
            JLabel.CENTER
        );
        sub.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        sub.setForeground(C_MUTED);
        sub.setAlignmentX(Component.CENTER_ALIGNMENT);

        hdr.add(titulo);
        hdr.add(Box.createVerticalStrut(4));
        hdr.add(sub);
        return hdr;
    }

    private JPanel construirCentro() {
        JPanel centro = new JPanel(new BorderLayout(0, 10));
        centro.setBackground(C_BG);
        centro.setBorder(BorderFactory.createEmptyBorder(12, 20, 16, 20));

        JPanel topo = new JPanel();
        topo.setBackground(C_BG);
        topo.setLayout(new BoxLayout(topo, BoxLayout.Y_AXIS));
        topo.add(construirPainelConfig());
        topo.add(Box.createVerticalStrut(8));
        topo.add(construirPainelStats());

        centro.add(topo,              BorderLayout.NORTH);
        centro.add(construirPainelLog(), BorderLayout.CENTER);
        return centro;
    }

    private JPanel construirPainelConfig() {
        JPanel outer = new JPanel(new BorderLayout());
        outer.setBackground(C_PANEL);
        outer.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));

        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        row.setBackground(C_PANEL);

        row.add(rotulo("Host:"));
        hostField = campoEscuro("0.0.0.0", 12);
        row.add(hostField);

        row.add(rotulo("Porta:"));
        portField = campoEscuro("5555", 7);
        row.add(portField);

        btnIniciar = botaoAcento("▶  Iniciar Broker", C_ACCENT);
        btnIniciar.addActionListener(e -> iniciarBroker());
        row.add(btnIniciar);

        btnParar = botaoAcento("⏹  Parar", C_RED);
        btnParar.setEnabled(false);
        btnParar.addActionListener(e -> pararBroker());
        row.add(btnParar);

        statusLbl = new JLabel("  ●  PARADO");
        statusLbl.setFont(new Font("Segoe UI", Font.BOLD, 11));
        statusLbl.setForeground(C_RED);
        row.add(statusLbl);

        outer.add(row, BorderLayout.WEST);
        return outer;
    }

    private JPanel construirPainelStats() {
        JPanel grid = new JPanel(new GridLayout(1, 4, 10, 0));
        grid.setBackground(C_BG);

        lblSensores = new JLabel("0");
        lblClientes = new JLabel("0");
        lblTopicos  = new JLabel("0");
        lblMsgs     = new JLabel("0");

        grid.add(cartaoStat("Sensores Conectados",  lblSensores));
        grid.add(cartaoStat("Clientes Conectados",  lblClientes));
        grid.add(cartaoStat("Tópicos Ativos",       lblTopicos));
        grid.add(cartaoStat("Mensagens Publicadas",  lblMsgs));
        return grid;
    }

    private JPanel cartaoStat(String titulo, JLabel valor) {
        JPanel card = new JPanel();
        card.setBackground(C_PANEL);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));

        JLabel lbl = new JLabel(titulo, JLabel.CENTER);
        lbl.setFont(new Font("Segoe UI", Font.PLAIN, 9));
        lbl.setForeground(C_MUTED);
        lbl.setAlignmentX(Component.CENTER_ALIGNMENT);

        valor.setFont(new Font("Segoe UI", Font.BOLD, 28));
        valor.setForeground(C_ACCENT2);
        valor.setAlignmentX(Component.CENTER_ALIGNMENT);

        card.add(lbl);
        card.add(valor);
        return card;
    }

    private JPanel construirPainelLog() {
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.setBackground(C_BG);

        JPanel hdrRow = new JPanel(new BorderLayout());
        hdrRow.setBackground(C_BG);
        JLabel ttl = new JLabel("📋  Log de Eventos");
        ttl.setFont(new Font("Segoe UI", Font.BOLD, 12));
        ttl.setForeground(C_TEXT);
        hdrRow.add(ttl, BorderLayout.WEST);

        JButton btnLimpar = new JButton("Limpar");
        btnLimpar.setFont(new Font("Segoe UI", Font.PLAIN, 9));
        btnLimpar.setBackground(C_BORDER);
        btnLimpar.setForeground(C_MUTED);
        btnLimpar.setBorderPainted(false);
        btnLimpar.setFocusPainted(false);
        btnLimpar.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnLimpar.addActionListener(e -> {
            try { logDoc.remove(0, logDoc.getLength()); } catch (BadLocationException ex) {}
        });
        hdrRow.add(btnLimpar, BorderLayout.EAST);
        panel.add(hdrRow, BorderLayout.NORTH);

        logPane = new JTextPane();
        logPane.setBackground(C_PANEL);
        logPane.setFont(new Font("Courier New", Font.PLAIN, 10));
        logPane.setEditable(false);
        logDoc = logPane.getStyledDocument();

        JScrollPane scroll = new JScrollPane(logPane);
        scroll.setBorder(BorderFactory.createLineBorder(C_BORDER));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private void iniciarBroker() {
        String host = hostField.getText().trim();
        int porta;
        try {
            porta = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            adicionarLog("⚠ Porta inválida!", C_RED);
            return;
        }

        try {
            InetAddress addr = host.equals("0.0.0.0") ? null : InetAddress.getByName(host);

            serverSocket = new ServerSocket(porta, 100, addr);
        } catch (IOException e) {
            adicionarLog("⚠ Erro ao abrir porta: " + e.getMessage(), C_RED);
            return;
        }

        final int portaFinal = porta;

        Thread servidor = new Thread(() -> {
            adicionarLog("🚀 Broker iniciado em " + host + ":" + portaFinal
                       + " — aguardando conexões...", C_GREEN);
            while (!serverSocket.isClosed()) {
                try {

                    Socket conexao = serverSocket.accept();
                    Thread handler = new Thread(new ManipuladorConexao(conexao));
                    handler.setDaemon(true);
                    handler.start();
                } catch (IOException e) {
                    if (!serverSocket.isClosed())
                        adicionarLog("⚠ Erro ao aceitar conexão: " + e.getMessage(), C_RED);
                    break;
                }
            }
        });
        servidor.setDaemon(true);
        servidor.start();

        btnIniciar.setEnabled(false);
        btnParar.setEnabled(true);
        statusLbl.setText("  ●  ATIVO  " + host + ":" + portaFinal);
        statusLbl.setForeground(C_GREEN);
    }

    private void pararBroker() {
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (IOException e) {}
        btnIniciar.setEnabled(true);
        btnParar.setEnabled(false);
        statusLbl.setText("  ●  PARADO");
        statusLbl.setForeground(C_RED);
        adicionarLog("⏹ Broker parado.", C_YELLOW);
    }

    void registrarSensor(PrintWriter saida, String sensorId, String topico, String unidade) {
        topicSensores .computeIfAbsent(topico, k -> Collections.synchronizedList(new ArrayList<>()));
        topicAssinantes.computeIfAbsent(topico, k -> Collections.synchronizedList(new ArrayList<>()));
        topicUnidade.put(topico, unidade);

        List<String> sensores = topicSensores.get(topico);
        if (!sensores.contains(sensorId)) sensores.add(sensorId);
        sensorSaidas.put(sensorId, saida);

        adicionarLog("✅ Sensor registrado: [" + sensorId + "] → tópico [" + topico + "]", C_GREEN);

        saida.println("ACK|Sensor " + sensorId + " registrado em '" + topico + "'");
    }

    void desregistrarSensor(String sensorId) {
        for (List<String> lista : topicSensores.values()) lista.remove(sensorId);
        sensorSaidas.remove(sensorId);
        adicionarLog("🔌 Sensor desconectado: [" + sensorId + "]", C_YELLOW);
    }

    void publicarMensagem(String sensorId, String topico, String valor,
                          String unidade, String alerta) {
        String hora = new SimpleDateFormat("HH:mm:ss").format(new Date());
        adicionarLog("📡 PUBLISH [" + topico + "] sensor=" + sensorId
                   + " valor=" + valor + unidade + " alerta=" + alerta, C_ACCENT2);
        contMensagens++;

        List<ClienteConn> assinantes = topicAssinantes.get(topico);
        if (assinantes == null) return;

        String envelope = "MESSAGE|" + topico + "|" + sensorId + "|"
                        + valor + "|" + unidade + "|" + alerta + "|" + hora;

        List<ClienteConn> mortos = new ArrayList<>();
        synchronized (assinantes) {
            for (ClienteConn cc : assinantes) {
                cc.saida.println(envelope);

                if (cc.saida.checkError()) mortos.add(cc);
            }
            assinantes.removeAll(mortos);
        }
    }

    void listarTopicos(PrintWriter saida) {

        StringBuilder sb = new StringBuilder("TOPICS|");
        topicSensores.forEach((topico, sensores) ->
            sb.append(topico).append(":").append(String.join(",", sensores)).append(";")
        );
        saida.println(sb.toString());
    }

    void assinarTopicos(PrintWriter saida, String clienteId, String[] topicos) {
        clienteSaidas.put(clienteId, saida);
        StringBuilder sb = new StringBuilder();
        for (String topico : topicos) {
            if (topico.isEmpty()) continue;
            topicAssinantes.computeIfAbsent(topico,
                k -> Collections.synchronizedList(new ArrayList<>()));
            List<ClienteConn> lista = topicAssinantes.get(topico);
            boolean jaExiste = lista.stream()
                .anyMatch(cc -> cc.clienteId.equals(clienteId));
            if (!jaExiste) lista.add(new ClienteConn(saida, clienteId));
            sb.append(topico).append(" ");
        }
        adicionarLog("🔔 Cliente [" + clienteId + "] assinou: [" + sb.toString().trim() + "]", C_GREEN);

        saida.println("ACK|Assinado: " + sb.toString().trim());
    }

    void cancelarAssinatura(PrintWriter saida, String clienteId, String[] topicos) {
        StringBuilder sb = new StringBuilder();
        for (String topico : topicos) {
            if (topico.isEmpty()) continue;
            List<ClienteConn> lista = topicAssinantes.get(topico);
            if (lista != null) lista.removeIf(cc -> cc.clienteId.equals(clienteId));
            sb.append(topico).append(" ");
        }
        adicionarLog("🔕 Cliente [" + clienteId + "] cancelou: [" + sb.toString().trim() + "]", C_YELLOW);
        saida.println("ACK|Desassinado: " + sb.toString().trim());
    }

    void desconectarCliente(String clienteId) {
        for (List<ClienteConn> lista : topicAssinantes.values())
            lista.removeIf(cc -> cc.clienteId.equals(clienteId));
        clienteSaidas.remove(clienteId);
        if (clienteId != null && !clienteId.isEmpty())
            adicionarLog("🔌 Cliente desconectado: [" + clienteId + "]", C_YELLOW);
    }

    class ManipuladorConexao implements Runnable {

        private final Socket socket;
        private String sensorId  = null;
        private String clienteId = null;

        ManipuladorConexao(Socket socket) { this.socket = socket; }

        @Override
        public void run() {
            String origem = socket.getInetAddress().getHostAddress() + ":" + socket.getPort();
            adicionarLog("🔗 Nova conexão de " + origem, C_TEXT);

            try (
                BufferedReader entrada = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), "UTF-8"));
                PrintWriter saida = new PrintWriter(
                    new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true)
            ) {
                String linha;

                while ((linha = entrada.readLine()) != null) {
                    if (linha.trim().isEmpty()) continue;

                    String[] partes = linha.split("\\|", -1);
                    String cmd = partes[0];

                    switch (cmd) {
                        case "REGISTER_SENSOR":

                            if (partes.length >= 4) {
                                sensorId = partes[1];
                                registrarSensor(saida, partes[1], partes[2], partes[3]);
                            }
                            break;

                        case "UNREGISTER_SENSOR":

                            if (partes.length >= 2) {
                                desregistrarSensor(partes[1]);
                                sensorId = null;
                            }
                            break;

                        case "PUBLISH":

                            if (partes.length >= 6)
                                publicarMensagem(partes[1], partes[2],
                                                 partes[3], partes[4], partes[5]);
                            break;

                        case "GET_TOPICS":

                            listarTopicos(saida);
                            break;

                        case "SUBSCRIBE":

                            if (partes.length >= 3) {
                                clienteId = partes[1];
                                String[] topicos = Arrays.copyOfRange(partes, 2, partes.length);
                                assinarTopicos(saida, partes[1], topicos);
                            }
                            break;

                        case "UNSUBSCRIBE":

                            if (partes.length >= 3) {
                                String[] topicos = Arrays.copyOfRange(partes, 2, partes.length);
                                cancelarAssinatura(saida, partes[1], topicos);
                            }
                            break;

                        default:
                            adicionarLog("⚠ Comando desconhecido de " + origem + ": " + cmd, C_YELLOW);
                    }
                }
            } catch (IOException e) {

            } finally {

                if (sensorId  != null) desregistrarSensor(sensorId);
                if (clienteId != null) desconectarCliente(clienteId);
                try { socket.close(); } catch (IOException e) {}
                adicionarLog("🔒 Conexão encerrada: " + origem, C_MUTED);
            }
        }
    }

    synchronized void adicionarLog(String msg, Color cor) {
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

    private void atualizarEstatisticas() {
        long topicosAtivos = topicSensores.entrySet().stream()
            .filter(e -> !e.getValue().isEmpty()).count();
        lblSensores.setText(String.valueOf(sensorSaidas.size()));
        lblClientes.setText(String.valueOf(clienteSaidas.size()));
        lblTopicos .setText(String.valueOf(topicosAtivos));
        lblMsgs    .setText(String.valueOf(contMensagens));
    }

    private JLabel rotulo(String texto) {
        JLabel l = new JLabel(texto);
        l.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        l.setForeground(C_TEXT);
        return l;
    }

    static JTextField campoEscuro(String texto, int cols) {
        JTextField f = new JTextField(texto, cols);
        f.setFont(new Font("Courier New", Font.PLAIN, 12));
        f.setBackground(new Color(15, 15, 26));
        f.setForeground(new Color(226, 232, 240));
        f.setCaretColor(new Color(226, 232, 240));
        f.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(45, 45, 78)),
            BorderFactory.createEmptyBorder(4, 8, 4, 8)
        ));
        return f;
    }

    static JButton botaoAcento(String texto, Color bg) {
        JButton b = new JButton(texto);
        b.setFont(new Font("Segoe UI", Font.BOLD, 11));
        b.setBackground(bg);
        b.setForeground(Color.WHITE);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setOpaque(true);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(BorderFactory.createEmptyBorder(7, 16, 7, 16));
        return b;
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception e) {  }

        SwingUtilities.invokeLater(Broker::new);
    }
}
