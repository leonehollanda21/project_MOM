import javax.swing.*;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class Cliente extends JFrame {

    private String  clienteId = "cliente_01";
    private boolean conectado = false;
    private Socket      socket;
    private PrintWriter saida;

    private final Set<String> topicosAssinados = new HashSet<>();

    private final Map<String, JCheckBox> checkboxTopicos = new LinkedHashMap<>();

    private int contMensagens = 0;

    private JLabel  lblStatus, lblContMensagens;
    private JButton btnConectar, btnListarTopicos, btnAssinar;
    private JPanel  painelTopicos;
    private JTextPane  feedPane;
    private StyledDocument feedDoc;

    public Cliente() {
        super("📡 Cliente IoT — MOM");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(780, 720);
        setMinimumSize(new Dimension(640, 560));
        setLocationRelativeTo(null);
        getContentPane().setBackground(Broker.C_BG);
        setLayout(new BorderLayout());

        add(construirCabecalho(), BorderLayout.NORTH);
        add(construirCorpo(),     BorderLayout.CENTER);

        setVisible(true);
    }

    private JPanel construirCabecalho() {
        JPanel hdr = new JPanel();
        hdr.setBackground(Broker.C_PANEL);
        hdr.setLayout(new BoxLayout(hdr, BoxLayout.Y_AXIS));
        hdr.setBorder(BorderFactory.createEmptyBorder(14, 20, 14, 20));

        JLabel titulo = new JLabel("📡  CLIENTE IoT", JLabel.CENTER);
        titulo.setFont(new Font("Segoe UI", Font.BOLD, 20));
        titulo.setForeground(Broker.C_ACCENT2);
        titulo.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel sub = new JLabel(
            "Consumidor de Tópicos  ·  Middleware Orientado a Mensagens",
            JLabel.CENTER
        );
        sub.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        sub.setForeground(Broker.C_MUTED);
        sub.setAlignmentX(Component.CENTER_ALIGNMENT);

        hdr.add(titulo);
        hdr.add(Box.createVerticalStrut(4));
        hdr.add(sub);
        return hdr;
    }

    private JPanel construirCorpo() {
        JPanel corpo = new JPanel(new BorderLayout(0, 10));
        corpo.setBackground(Broker.C_BG);
        corpo.setBorder(BorderFactory.createEmptyBorder(12, 20, 16, 20));

        JPanel topo = new JPanel();
        topo.setBackground(Broker.C_BG);
        topo.setLayout(new BoxLayout(topo, BoxLayout.Y_AXIS));
        topo.add(secaoConexao());
        topo.add(Box.createVerticalStrut(10));
        topo.add(secaoTopicos());

        corpo.add(topo,        BorderLayout.NORTH);
        corpo.add(secaoFeed(), BorderLayout.CENTER);
        return corpo;
    }

    private JPanel secaoConexao() {
        JPanel painel = painelSecao("⚙️  Conexão com o Broker");

        JPanel linha = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        linha.setBackground(Broker.C_PANEL);

        linha.add(rotulo("ID Cliente:"));
        JTextField txtId = Broker.campoEscuro("cliente_01", 10);
        linha.add(txtId);

        linha.add(rotulo("Host:"));
        JTextField txtHost = Broker.campoEscuro("localhost", 12);
        linha.add(txtHost);

        linha.add(rotulo("Porta:"));
        JTextField txtPorta = Broker.campoEscuro("5555", 6);
        linha.add(txtPorta);

        btnConectar = Broker.botaoAcento("🔗  Conectar", Broker.C_ACCENT);
        btnConectar.addActionListener(e -> {
            clienteId = txtId.getText().trim();
            alternarConexao(txtHost.getText().trim(), txtPorta.getText().trim());
        });
        linha.add(btnConectar);

        lblStatus = new JLabel("  ●  DESCONECTADO");
        lblStatus.setFont(new Font("Segoe UI", Font.BOLD, 10));
        lblStatus.setForeground(Broker.C_RED);
        linha.add(lblStatus);

        painel.add(linha, BorderLayout.CENTER);
        return painel;
    }

    private JPanel secaoTopicos() {
        JPanel painel = painelSecao("📋  Tópicos Disponíveis");

        JPanel botoesRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        botoesRow.setBackground(Broker.C_PANEL);

        btnListarTopicos = Broker.botaoAcento("🔍  Listar Tópicos", new Color(15, 118, 110));
        btnListarTopicos.setEnabled(false);
        btnListarTopicos.addActionListener(e -> listarTopicos());
        botoesRow.add(btnListarTopicos);

        btnAssinar = Broker.botaoAcento("✅  Aplicar Assinaturas", Broker.C_ACCENT);
        btnAssinar.setEnabled(false);
        btnAssinar.addActionListener(e -> aplicarAssinaturas());
        botoesRow.add(btnAssinar);

        painel.add(botoesRow, BorderLayout.NORTH);

        painelTopicos = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        painelTopicos.setBackground(Broker.C_PANEL);
        painelTopicos.setMinimumSize(new Dimension(0, 70));

        JLabel dica = new JLabel(
            "  Conecte-se ao Broker e clique em 'Listar Tópicos'");
        dica.setFont(new Font("Segoe UI", Font.ITALIC, 11));
        dica.setForeground(Broker.C_MUTED);
        painelTopicos.add(dica);

        painel.add(painelTopicos, BorderLayout.CENTER);
        return painel;
    }

    private JPanel secaoFeed() {
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.setBackground(Broker.C_BG);

        JPanel hdrRow = new JPanel(new BorderLayout());
        hdrRow.setBackground(Broker.C_BG);

        JLabel ttl = new JLabel("📨  Feed de Mensagens Recebidas");
        ttl.setFont(new Font("Segoe UI", Font.BOLD, 12));
        ttl.setForeground(Broker.C_TEXT);
        hdrRow.add(ttl, BorderLayout.WEST);

        JPanel direita = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        direita.setBackground(Broker.C_BG);
        lblContMensagens = new JLabel("0 mensagens");
        lblContMensagens.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        lblContMensagens.setForeground(Broker.C_MUTED);
        direita.add(lblContMensagens);

        JButton btnLimpar = new JButton("Limpar");
        btnLimpar.setFont(new Font("Segoe UI", Font.PLAIN, 9));
        btnLimpar.setBackground(Broker.C_BORDER);
        btnLimpar.setForeground(Broker.C_MUTED);
        btnLimpar.setBorderPainted(false);
        btnLimpar.setFocusPainted(false);
        btnLimpar.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnLimpar.addActionListener(e -> {
            try {
                feedDoc.remove(0, feedDoc.getLength());
                contMensagens = 0;
                lblContMensagens.setText("0 mensagens");
            } catch (BadLocationException ex) {}
        });
        direita.add(btnLimpar);
        hdrRow.add(direita, BorderLayout.EAST);
        panel.add(hdrRow, BorderLayout.NORTH);

        feedPane = new JTextPane();
        feedPane.setBackground(Broker.C_PANEL);
        feedPane.setFont(new Font("Courier New", Font.PLAIN, 11));
        feedPane.setEditable(false);
        feedDoc = feedPane.getStyledDocument();

        JScrollPane scroll = new JScrollPane(feedPane);
        scroll.setBorder(BorderFactory.createLineBorder(Broker.C_BORDER));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private void alternarConexao(String host, String portaStr) {
        if (!conectado) {

            int porta;
            try { porta = Integer.parseInt(portaStr); }
            catch (NumberFormatException e) {
                adicionarFeed("⚠ Porta inválida.", Broker.C_RED, null);
                return;
            }

            try {

                socket   = new Socket(host, porta);
                saida    = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
                conectado = true;

                Thread leitor = new Thread(this::escutarBroker);
                leitor.setDaemon(true);
                leitor.start();

                lblStatus.setText("  ●  CONECTADO");
                lblStatus.setForeground(Broker.C_GREEN);
                btnConectar.setText("🔌  Desconectar");
                btnListarTopicos.setEnabled(true);
                btnAssinar.setEnabled(true);
                adicionarFeed("✅ Conectado ao Broker " + host + ":" + porta
                            + " como [" + clienteId + "]", Broker.C_GREEN, null);

            } catch (IOException e) {
                adicionarFeed("⚠ Erro ao conectar: " + e.getMessage(), Broker.C_RED, null);
            }

        } else {

            if (saida != null && !topicosAssinados.isEmpty()) {

                StringBuilder cmd = new StringBuilder("UNSUBSCRIBE|" + clienteId);
                for (String t : topicosAssinados) cmd.append("|").append(t);
                saida.println(cmd.toString());
            }
            try { if (socket != null) socket.close(); } catch (IOException e) {}
            conectado = false;
            topicosAssinados.clear();

            lblStatus.setText("  ●  DESCONECTADO");
            lblStatus.setForeground(Broker.C_RED);
            btnConectar.setText("🔗  Conectar");
            btnListarTopicos.setEnabled(false);
            btnAssinar.setEnabled(false);
            adicionarFeed("🔌 Desconectado do Broker.", Broker.C_YELLOW, null);
        }
    }

    private void listarTopicos() {
        if (!conectado || saida == null) return;
        saida.println("GET_TOPICS");
    }

    private void aplicarAssinaturas() {
        if (!conectado || saida == null) return;

        Set<String> paraAssinar    = new HashSet<>();
        Set<String> paraCancelar   = new HashSet<>();

        for (Map.Entry<String, JCheckBox> entry : checkboxTopicos.entrySet()) {
            String  topico  = entry.getKey();
            boolean marcado = entry.getValue().isSelected();
            if (marcado  && !topicosAssinados.contains(topico)) paraAssinar.add(topico);
            if (!marcado &&  topicosAssinados.contains(topico)) paraCancelar.add(topico);
        }

        if (!paraAssinar.isEmpty()) {

            StringBuilder cmd = new StringBuilder("SUBSCRIBE|" + clienteId);
            for (String t : paraAssinar) cmd.append("|").append(t);
            saida.println(cmd.toString());
            topicosAssinados.addAll(paraAssinar);
        }
        if (!paraCancelar.isEmpty()) {

            StringBuilder cmd = new StringBuilder("UNSUBSCRIBE|" + clienteId);
            for (String t : paraCancelar) cmd.append("|").append(t);
            saida.println(cmd.toString());
            topicosAssinados.removeAll(paraCancelar);
        }
    }

    private void escutarBroker() {
        try (BufferedReader entrada = new BufferedReader(

                new InputStreamReader(socket.getInputStream(), "UTF-8"))) {
            String linha;
            while ((linha = entrada.readLine()) != null) {
                processarMensagemBroker(linha);
            }
        } catch (IOException e) {
            if (conectado) {
                conectado = false;
                SwingUtilities.invokeLater(() -> {
                    lblStatus.setText("  ●  DESCONECTADO");
                    lblStatus.setForeground(Broker.C_RED);
                    btnConectar.setText("🔗  Conectar");
                    btnListarTopicos.setEnabled(false);
                    btnAssinar.setEnabled(false);
                });
                adicionarFeed("⚠ Conexão com o Broker perdida.", Broker.C_RED, null);
            }
        }
    }

    private void processarMensagemBroker(String linha) {
        String[] partes = linha.split("\\|", -1);
        if (partes.length == 0) return;

        switch (partes[0]) {

            case "TOPICS":

                String dadosTopicos = partes.length >= 2 ? partes[1] : "";
                Map<String, java.util.List<String>> topicos = parseTopicos(dadosTopicos);
                SwingUtilities.invokeLater(() -> atualizarPainelTopicos(topicos));
                break;

            case "MESSAGE":

                if (partes.length >= 7) {
                    String topico   = partes[1];
                    String sensorId = partes[2];
                    String valor    = partes[3];
                    String unidade  = partes[4];
                    String alerta   = partes[5];
                    String hora     = partes[6];

                    Color  cor;
                    String icone;
                    if ("ALERTA_MAX".equals(alerta))      { cor = Broker.C_RED;                   icone = "🔴"; }
                    else if ("ALERTA_MIN".equals(alerta)) { cor = new Color(100, 149, 237);        icone = "🔵"; }
                    else                                  { cor = Broker.C_GREEN;                  icone = "🟢"; }

                    String msg = String.format(
                        "[%s] %s  Tópico: %-12s  Sensor: %-12s  Valor: %s%s  [%s]",
                        hora, icone, topico.toUpperCase(), sensorId, valor, unidade, alerta
                    );
                    adicionarFeed(msg, cor, alerta);
                }
                break;

            case "ACK":
                if (partes.length >= 2)
                    adicionarFeed("← " + partes[1], Broker.C_MUTED, null);
                break;
        }
    }

    private Map<String, java.util.List<String>> parseTopicos(String topicosStr) {
        Map<String, java.util.List<String>> mapa = new LinkedHashMap<>();
        if (topicosStr == null || topicosStr.isEmpty()) return mapa;
        for (String entrada : topicosStr.split(";")) {
            if (entrada.isEmpty()) continue;
            String[] kv = entrada.split(":", 2);
            String nomeTopico = kv[0].trim();
            java.util.List<String> sensores = new ArrayList<>();
            if (kv.length > 1 && !kv[1].isEmpty()) {
                for (String s : kv[1].split(",")) {
                    String sid = s.trim();
                    if (!sid.isEmpty()) sensores.add(sid);
                }
            }
            mapa.put(nomeTopico, sensores);
        }
        return mapa;
    }

    private void atualizarPainelTopicos(Map<String, java.util.List<String>> topicos) {
        painelTopicos.removeAll();
        checkboxTopicos.clear();

        if (topicos.isEmpty()) {
            JLabel aviso = new JLabel("  Nenhum tópico disponível no momento.");
            aviso.setFont(new Font("Segoe UI", Font.ITALIC, 11));
            aviso.setForeground(Broker.C_MUTED);
            painelTopicos.add(aviso);
            painelTopicos.revalidate();
            painelTopicos.repaint();
            return;
        }

        Map<String, Color>  coresTopico = new HashMap<>();
        coresTopico.put("temperatura", new Color(248, 113, 113));
        coresTopico.put("umidade",     new Color(78,  205, 196));
        coresTopico.put("velocidade",  new Color(69,  183, 209));

        Map<String, String> emojisTopico = new HashMap<>();
        emojisTopico.put("temperatura", "🌡️");
        emojisTopico.put("umidade",     "💧");
        emojisTopico.put("velocidade",  "💨");

        for (Map.Entry<String, java.util.List<String>> entry : topicos.entrySet()) {
            String nomeTopico = entry.getKey();
            java.util.List<String> sensores = entry.getValue();

            Color  cor   = coresTopico.getOrDefault(nomeTopico, Broker.C_ACCENT2);
            String emoji = emojisTopico.getOrDefault(nomeTopico, "📡");

            JPanel card = new JPanel();
            card.setBackground(new Color(20, 20, 40));
            card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
            card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(cor, 1),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)
            ));

            JCheckBox cb = new JCheckBox(emoji + "  " + nomeTopico.toUpperCase());
            cb.setFont(new Font("Segoe UI", Font.BOLD, 12));
            cb.setForeground(cor);
            cb.setBackground(new Color(20, 20, 40));
            cb.setFocusPainted(false);
            cb.setSelected(topicosAssinados.contains(nomeTopico));
            card.add(cb);

            if (!sensores.isEmpty()) {
                JLabel lblSensores = new JLabel("  Sensores: " + String.join(", ", sensores));
                lblSensores.setFont(new Font("Segoe UI", Font.PLAIN, 9));
                lblSensores.setForeground(Broker.C_MUTED);
                card.add(lblSensores);
            }

            checkboxTopicos.put(nomeTopico, cb);
            painelTopicos.add(card);
        }

        painelTopicos.revalidate();
        painelTopicos.repaint();
    }

    private JPanel painelSecao(String titulo) {
        JPanel outer = new JPanel(new BorderLayout());
        outer.setBackground(Broker.C_PANEL);
        outer.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Broker.C_BORDER),
            BorderFactory.createEmptyBorder(10, 14, 10, 14)
        ));

        JLabel ttl = new JLabel(titulo);
        ttl.setFont(new Font("Segoe UI", Font.BOLD, 11));
        ttl.setForeground(Broker.C_MUTED);
        ttl.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        outer.add(ttl, BorderLayout.NORTH);
        return outer;
    }

    private JLabel rotulo(String texto) {
        JLabel l = new JLabel(texto);
        l.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        l.setForeground(Broker.C_TEXT);
        return l;
    }

    void adicionarFeed(String msg, Color cor, String alerta) {
        SwingUtilities.invokeLater(() -> {
            try {
                SimpleAttributeSet attr = new SimpleAttributeSet();
                StyleConstants.setForeground(attr, cor);
                StyleConstants.setFontFamily(attr, "Courier New");
                StyleConstants.setFontSize(attr, 11);

                if ("ALERTA_MAX".equals(alerta) || "ALERTA_MIN".equals(alerta))
                    StyleConstants.setBold(attr, true);

                feedDoc.insertString(feedDoc.getLength(), msg + "\n", attr);
                feedPane.setCaretPosition(feedDoc.getLength());
                contMensagens++;
                lblContMensagens.setText(contMensagens + " mensagens");
            } catch (BadLocationException ex) {}
        });
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception e) {}
        SwingUtilities.invokeLater(Cliente::new);
    }
}
