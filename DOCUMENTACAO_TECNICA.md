# Documentação Técnica — Projeto MOM IoT

**Instituto Federal do Ceará — Engenharia de Computação**  
**Programação Paralela e Distribuída — 2026.1 · Prof. Cidcley T. de Souza**

---

## Sumário

1. [Visão Geral do Sistema](#1-visão-geral-do-sistema)
2. [Arquitetura e Fluxo de Dados](#2-arquitetura-e-fluxo-de-dados)
3. [Protocolo de Comunicação](#3-protocolo-de-comunicação)
4. [Broker — Como Funciona](#4-broker--como-funciona)
5. [Sensor — Como Funciona](#5-sensor--como-funciona)
6. [Cliente — Como Funciona](#6-cliente--como-funciona)
7. [Paralelismo e Threads](#7-paralelismo-e-threads)
8. [Segurança de Threads no Broker](#8-segurança-de-threads-no-broker)
9. [Ciclo de Vida Completo — Passo a Passo](#9-ciclo-de-vida-completo--passo-a-passo)

---

## 1. Visão Geral do Sistema

O projeto implementa um **Middleware Orientado a Mensagens (MOM)** para uma rede IoT simulada, seguindo o padrão **Publish/Subscribe** — o mesmo padrão usado pelo ActiveMQ nos exemplos da disciplina (`Publisher.java`, `Subscriber.java`).

A diferença é que aqui o Broker foi implementado do zero com **Java puro** (sem ActiveMQ), usando **Sockets TCP** e **threads** para gerenciar múltiplas conexões simultâneas.

| Componente | Arquivo | Papel no padrão Pub/Sub |
|---|---|---|
| **Broker** | `Broker.java` | Intermediário — recebe, filtra e encaminha mensagens |
| **Sensor** | `Sensor.java` | **Publisher** — produz e publica leituras |
| **Cliente** | `Cliente.java` | **Subscriber** — consome mensagens de tópicos assinados |

---

## 2. Arquitetura e Fluxo de Dados

```
┌──────────────────────────────────────────────────────────────────────────┐
│                          BROKER (porta 5555)                             │
│                                                                          │
│   topicSensores:   { "temperatura" → ["temp_01", "temp_02"] }           │
│   topicAssinantes: { "temperatura" → [ClienteConn(cliente_01), ...] }   │
│   sensorSaidas:    { "temp_01" → PrintWriter }                          │
│   clienteSaidas:   { "cliente_01" → PrintWriter }                       │
└───────────▲──────────────────────────────────────────────────────────────┘
            │  TCP                                  │  TCP
            │                                       │
  ┌─────────┴──────────┐               ┌────────────┴───────────┐
  │   SENSOR (temp_01)  │               │   CLIENTE (cliente_01)  │
  │  Publica ALERTA_MAX │               │  Assina "temperatura"   │
  │  PUBLISH|temp_01|   │               │  Recebe MESSAGE em      │
  │  temperatura|105.0  │               │  tempo real             │
  │  |°C|ALERTA_MAX     │               │                         │
  └────────────────────┘               └─────────────────────────┘
```

**Fluxo de uma mensagem de alerta:**

```
Sensor (temp_01)                  Broker                    Cliente (cliente_01)
      │                              │                              │
      │─── PUBLISH|temp_01|... ─────►│                              │
      │                              │  busca assinantes do tópico  │
      │                              │  "temperatura"               │
      │                              │─── MESSAGE|temperatura|... ─►│
      │                              │                              │ exibe no feed
```

---

## 3. Protocolo de Comunicação

### 3.1 Transporte

A comunicação usa **TCP/IP** com **texto codificado em UTF-8**. Cada mensagem é uma **linha de texto** terminada em `\n`. Os campos dentro de cada mensagem são separados pelo caractere `|`.

```
"PUBLISH|temp_01|temperatura|105.0|°C|ALERTA_MAX\n"
```

Isso é o mesmo conceito de protocolo baseado em texto do JMS, mas sem depender do ActiveMQ.

### 3.2 Tabela Completa de Mensagens

#### Sensor → Broker

| Mensagem | Formato | Quando é enviada |
|---|---|---|
| `REGISTER_SENSOR` | `REGISTER_SENSOR\|id\|topico\|unidade` | Ao conectar no Broker |
| `UNREGISTER_SENSOR` | `UNREGISTER_SENSOR\|id` | Ao desconectar |
| `PUBLISH` | `PUBLISH\|id\|topico\|valor\|unidade\|alerta` | Ao cruzar limite ou publicar manualmente |

#### Cliente → Broker

| Mensagem | Formato | Quando é enviada |
|---|---|---|
| `GET_TOPICS` | `GET_TOPICS` | Ao clicar em "Listar Tópicos" |
| `SUBSCRIBE` | `SUBSCRIBE\|clienteId\|topico1\|topico2\|...` | Ao aplicar assinaturas |
| `UNSUBSCRIBE` | `UNSUBSCRIBE\|clienteId\|topico1\|...` | Ao desmarcar tópico ou desconectar |

#### Broker → Sensor / Cliente

| Mensagem | Formato | Quando é enviada |
|---|---|---|
| `ACK` | `ACK\|texto` | Confirmação de registro ou assinatura |
| `TOPICS` | `TOPICS\|topico1:sensor1,sensor2;topico2:sensor3;` | Resposta ao `GET_TOPICS` |
| `MESSAGE` | `MESSAGE\|topico\|sensorId\|valor\|unidade\|alerta\|hora` | Quando um sensor publica |

### 3.3 Exemplos Reais de Trocas

**Registro de sensor:**
```
Sensor  →  REGISTER_SENSOR|temp_01|temperatura|°C
Broker  →  ACK|Sensor temp_01 registrado em 'temperatura'
```

**Publicação de alerta:**
```
Sensor  →  PUBLISH|temp_01|temperatura|105.0|°C|ALERTA_MAX
Broker  →  MESSAGE|temperatura|temp_01|105.0|°C|ALERTA_MAX|14:32:07  (para cada assinante)
```

**Listagem de tópicos:**
```
Cliente →  GET_TOPICS
Broker  →  TOPICS|temperatura:temp_01,temp_02;umidade:umid_01;
```

**Assinatura:**
```
Cliente →  SUBSCRIBE|cliente_01|temperatura|umidade
Broker  →  ACK|Assinado: temperatura umidade
```

---

## 4. Broker — Como Funciona

### 4.1 Estado Interno (`Broker.java`, linhas 73–84)

O Broker mantém **cinco estruturas de dados** principais, todas `ConcurrentHashMap` para permitir acesso simultâneo por múltiplas threads:

```java
// topico → lista de IDs de sensores registrados
Map<String, List<String>>      topicSensores    = new ConcurrentHashMap<>();

// topico → unidade de medida (°C, %, km/h)
Map<String, String>            topicUnidade     = new ConcurrentHashMap<>();

// topico → lista de conexões de clientes assinantes
Map<String, List<ClienteConn>> topicAssinantes  = new ConcurrentHashMap<>();

// sensorId → PrintWriter de saída do sensor
Map<String, PrintWriter>       sensorSaidas     = new ConcurrentHashMap<>();

// clienteId → PrintWriter de saída do cliente
Map<String, PrintWriter>       clienteSaidas    = new ConcurrentHashMap<>();
```

**`ClienteConn`** é uma classe interna simples que agrupa o `PrintWriter` de saída e o ID do cliente, usada para enviar mensagens para os assinantes corretos.

### 4.2 Iniciando o Servidor (`iniciarBroker`, linha 276)

```java
serverSocket = new ServerSocket(porta, 100, addr);
// ↑ abre o ServerSocket na porta configurada

Thread servidor = new Thread(() -> {
    while (!serverSocket.isClosed()) {
        Socket conexao = serverSocket.accept();  // bloqueia aguardando conexão
        Thread handler = new Thread(new ManipuladorConexao(conexao));
        handler.setDaemon(true);
        handler.start();  // ← nova thread para cada conexão
    }
});
```

O loop principal aceita conexões e **delega cada uma para uma thread nova** (`ManipuladorConexao`). Isso é o **coração do paralelismo** do Broker.

### 4.3 ManipuladorConexao — Thread por Conexão (linha 437)

Esta classe `implements Runnable` é a que executa dentro de cada thread:

```java
public void run() {
    BufferedReader entrada = new BufferedReader(...);
    PrintWriter saida = new PrintWriter(...);

    String linha;
    while ((linha = entrada.readLine()) != null) {  // bloqueia aguardando dados
        String[] partes = linha.split("\\|", -1);
        switch (partes[0]) {
            case "REGISTER_SENSOR": ...
            case "PUBLISH":         ...
            case "GET_TOPICS":      ...
            case "SUBSCRIBE":       ...
            ...
        }
    }
    // ao sair do loop: conexão encerrada → limpeza automática no finally
}
```

O `readLine()` é **bloqueante**: a thread dorme até chegar dados, sem consumir CPU.

### 4.4 Roteamento de Mensagens — `publicarMensagem` (linha 354)

Este é o método mais importante do Broker — implementa o roteamento pub/sub:

```java
void publicarMensagem(String sensorId, String topico, String valor, ...) {
    // 1. Monta o envelope MESSAGE
    String envelope = "MESSAGE|" + topico + "|" + sensorId + "|" + valor + ...;

    // 2. Busca todos os clientes assinantes deste tópico
    List<ClienteConn> assinantes = topicAssinantes.get(topico);

    // 3. Envia para cada um
    synchronized (assinantes) {
        for (ClienteConn cc : assinantes) {
            cc.saida.println(envelope);
            if (cc.saida.checkError()) mortos.add(cc);  // detecta conexão morta
        }
        assinantes.removeAll(mortos);  // limpa conexões encerradas
    }
}
```

**Ponto-chave:** o Sensor não sabe quem são os Clientes. Ele apenas publica no tópico. O Broker resolve a entrega — isso é o padrão Publish/Subscribe.

### 4.5 Limpeza Automática (bloco `finally`, linha 516)

Quando um sensor ou cliente desconecta (seja normalmente ou por queda de rede), o `finally` garante a limpeza:

```java
} finally {
    if (sensorId  != null) desregistrarSensor(sensorId);   // remove do topicSensores
    if (clienteId != null) desconectarCliente(clienteId);  // remove de topicAssinantes
    socket.close();
}
```

---

## 5. Sensor — Como Funciona

### 5.1 Estado do Sensor (`Sensor.java`, linhas 53–68)

```java
private int    tipoIndex   = 0;        // 0=Temperatura, 1=Umidade, 2=Velocidade
private String sensorId    = "sensor_01";
private double valorAtual  = 25.0;
private double limiteMin   = 0.0;
private double limiteMax   = 100.0;
private String ultimoAlerta = "NORMAL"; // controla transição de estado

private boolean atualizando = false;   // evita loop circular slider ↔ spinner
private Socket      socket;
private PrintWriter saida;
```

### 5.2 Conexão com o Broker (`alternarConexao`, linha 336)

```java
socket = new Socket(host, porta);     // abre conexão TCP
saida  = new PrintWriter(..., true);  // saída com auto-flush

// Envia registro imediatamente
saida.println("REGISTER_SENSOR|" + sensorId + "|" + topico + "|" + unidade);

// Cria thread de escuta para ACKs em background
Thread leitor = new Thread(() -> {
    BufferedReader entrada = new BufferedReader(...);
    while ((linha = entrada.readLine()) != null) {
        SwingUtilities.invokeLater(() -> adicionarLog("← " + msg, ...));
    }
});
leitor.setDaemon(true);
leitor.start();
```

A thread `leitor` é **daemon** — encerra automaticamente quando o programa fecha.

### 5.3 Detecção e Publicação de Alertas (`verificarEPublicar`, linha 415)

Este é o mecanismo central do Sensor. É chamado toda vez que o valor muda:

```java
private void verificarEPublicar() {
    String alerta = detectarAlerta();       // "NORMAL", "ALERTA_MAX" ou "ALERTA_MIN"
    if (!alerta.equals(ultimoAlerta)) {     // só publica quando o ESTADO muda
        ultimoAlerta = alerta;
        if (conectado) publicarAlerta(alerta);
    }
    atualizarLabelAlerta(alerta);           // atualiza visual imediatamente
}

private String detectarAlerta() {
    if (valorAtual > limiteMax) return "ALERTA_MAX";
    if (valorAtual < limiteMin) return "ALERTA_MIN";
    return "NORMAL";
}
```

**Por que `ultimoAlerta`?** Sem ele, o sensor publicaria uma mensagem a cada pequeno movimento do slider. Com ele, só publica **na transição** (ex: quando cruza o limite pela primeira vez). O estado é comparado a cada mudança — só muda a publicação quando o resultado muda.

### 5.4 Formatação da Mensagem PUBLISH (`publicarAlerta`, linha 430)

```java
String mensagem = "PUBLISH|" + sensorId + "|" + topico
                + "|" + String.format("%.1f", valorAtual)   // 1 casa decimal
                + "|" + unidade + "|" + alerta;
saida.println(mensagem);
```

Exemplo gerado: `PUBLISH|temp_01|temperatura|105.0|°C|ALERTA_MAX`

### 5.5 Sincronização Slider ↔ Spinner (flag `atualizando`)

O slider e o spinner são sincronizados, mas mudar um acionaria o outro em loop infinito. A flag `atualizando` quebra o ciclo:

```java
slider.addChangeListener(e -> {
    if (!atualizando) {
        atualizando = true;           // trava
        valorAtual = slider.getValue() / 10.0;
        spinValor.setValue(valorAtual); // atualiza spinner SEM acionar verificar
        atualizarDisplay();
        if (!slider.getValueIsAdjusting()) verificarEPublicar(); // só ao soltar
        atualizando = false;          // libera
    }
});
```

> **Nota:** `getValueIsAdjusting()` evita publicar alertas enquanto o usuário ainda está arrastando o slider — só publica ao soltar.

---

## 6. Cliente — Como Funciona

### 6.1 Conexão e Thread de Escuta (`alternarConexao`, linha 249)

```java
socket = new Socket(host, porta);
saida  = new PrintWriter(..., true);

// Thread de escuta em background — recebe mensagens do Broker
Thread leitor = new Thread(this::escutarBroker);
leitor.setDaemon(true);
leitor.start();
```

### 6.2 Loop de Escuta (`escutarBroker`, linha 344)

```java
private void escutarBroker() {
    BufferedReader entrada = new BufferedReader(...);
    String linha;
    while ((linha = entrada.readLine()) != null) {  // bloqueia até chegar dados
        processarMensagemBroker(linha);              // despacha para o handler correto
    }
}
```

Este loop roda indefinidamente em background. Cada linha recebida é despachada para `processarMensagemBroker`.

### 6.3 Processamento de Mensagens Recebidas (`processarMensagemBroker`, linha 370)

```java
switch (partes[0]) {
    case "TOPICS":
        // "TOPICS|temperatura:temp_01,temp_02;umidade:umid_01;"
        // → parseia e reconstrói os cards de checkbox na GUI
        SwingUtilities.invokeLater(() -> atualizarPainelTopicos(topicos));
        break;

    case "MESSAGE":
        // "MESSAGE|temperatura|temp_01|105.0|°C|ALERTA_MAX|14:32:07"
        // → formata e exibe no feed com a cor do tipo de alerta
        adicionarFeed(msg, cor, alerta);
        break;

    case "ACK":
        // Confirmação do Broker → exibe discretamente no feed
        adicionarFeed("← " + partes[1], C_MUTED, null);
        break;
}
```

### 6.4 Aplicando Assinaturas (`aplicarAssinaturas`, linha 316)

Este método compara o **estado atual dos checkboxes** com as **assinaturas ativas** e envia apenas as diferenças:

```java
for (Map.Entry<String, JCheckBox> entry : checkboxTopicos.entrySet()) {
    String  topico  = entry.getKey();
    boolean marcado = entry.getValue().isSelected();

    if (marcado  && !topicosAssinados.contains(topico)) paraAssinar.add(topico);
    if (!marcado &&  topicosAssinados.contains(topico)) paraCancelar.add(topico);
}

// Envia um único SUBSCRIBE com todos os tópicos a assinar
if (!paraAssinar.isEmpty()) {
    StringBuilder cmd = new StringBuilder("SUBSCRIBE|" + clienteId);
    for (String t : paraAssinar) cmd.append("|").append(t);
    saida.println(cmd.toString());  // ex: "SUBSCRIBE|cliente_01|temperatura|umidade"
}
```

### 6.5 Parsing da Resposta TOPICS (`parseTopicos`, linha 424)

```java
// Entrada: "temperatura:temp_01,temp_02;umidade:umid_01;"
for (String entrada : topicosStr.split(";")) {     // divide por tópico
    String[] kv = entrada.split(":", 2);            // divide nome:sensores
    String nomeTopico = kv[0].trim();
    for (String s : kv[1].split(",")) {             // divide IDs dos sensores
        sensores.add(s.trim());
    }
    mapa.put(nomeTopico, sensores);
}
```

### 6.6 Exibição Visual no Feed (`adicionarFeed`, linha 537)

```java
void adicionarFeed(String msg, Color cor, String alerta) {
    SwingUtilities.invokeLater(() -> {  // sempre na EDT
        SimpleAttributeSet attr = new SimpleAttributeSet();
        StyleConstants.setForeground(attr, cor);   // cor da mensagem
        if ("ALERTA_MAX".equals(alerta) || "ALERTA_MIN".equals(alerta))
            StyleConstants.setBold(attr, true);    // alertas em negrito

        feedDoc.insertString(feedDoc.getLength(), msg + "\n", attr);
        feedPane.setCaretPosition(feedDoc.getLength());  // scroll automático
    });
}
```

---

## 7. Paralelismo e Threads

O projeto usa **multithreading** como mecanismo central de paralelismo. Cada componente tem suas próprias threads com papéis distintos:

### Broker — N Threads de Conexão

```
Thread Principal (GUI Swing EDT)
  └─ javax.swing.Timer → atualiza contadores a cada 1s

Thread do Servidor
  └─ loop: accept() → cria nova ManipuladorConexao por conexão

Thread ManipuladorConexao #1 (sensor temp_01)   ←── Thread daemon
Thread ManipuladorConexao #2 (sensor umid_01)   ←── Thread daemon
Thread ManipuladorConexao #3 (cliente_01)       ←── Thread daemon
Thread ManipuladorConexao #4 (cliente_02)       ←── Thread daemon
... (uma por conexão ativa)
```

### Sensor — 2 Threads

```
Thread Principal (GUI Swing EDT)
  └─ responde eventos: slider, spinner, botões

Thread leitor (daemon)
  └─ readLine() bloqueante → recebe ACKs do Broker
     → SwingUtilities.invokeLater() → atualiza GUI na EDT
```

### Cliente — 2 Threads

```
Thread Principal (GUI Swing EDT)
  └─ responde eventos: botões, checkboxes

Thread escutarBroker (daemon)
  └─ readLine() bloqueante → recebe TOPICS, MESSAGE, ACK
     → SwingUtilities.invokeLater() → atualiza GUI na EDT
```

### Por que `SwingUtilities.invokeLater()`?

O Swing não é thread-safe. Modificar componentes de GUI de fora da **EDT (Event Dispatch Thread)** causa comportamento imprevisível. Por isso, qualquer atualização de GUI feita dentro de threads de rede usa `invokeLater` para enfileirar a operação na EDT:

```java
// ✅ Correto — atualização agendada na EDT
SwingUtilities.invokeLater(() -> lblStatus.setText("● CONECTADO"));

// ❌ Errado — chamado diretamente de thread de rede
lblStatus.setText("● CONECTADO");  // pode corromper o estado da GUI
```

---

## 8. Segurança de Threads no Broker

O Broker precisa ser **thread-safe** porque múltiplas threads de conexão acessam os mesmos dados simultaneamente. Duas estratégias são usadas:

### ConcurrentHashMap (linhas 73–82)

```java
// Permite leituras/escritas simultâneas de múltiplas threads
private final Map<String, List<String>> topicSensores = new ConcurrentHashMap<>();
```

`ConcurrentHashMap` permite operações simultâneas sem bloquear o mapa inteiro — cada segmento tem seu próprio lock interno.

### synchronized na lista de assinantes (linha 372)

```java
synchronized (assinantes) {
    for (ClienteConn cc : assinantes) {
        cc.saida.println(envelope);  // envia MESSAGE para cada assinante
        if (cc.saida.checkError()) mortos.add(cc);
    }
    assinantes.removeAll(mortos);
}
```

O `synchronized` garante que a iteração + remoção de conexões mortas ocorra atomicamente, sem que outra thread adicione ou remova assinantes no meio da operação.

### computeIfAbsent (linha 336)

```java
topicSensores.computeIfAbsent(topico, k -> Collections.synchronizedList(new ArrayList<>()));
```

Garante que a criação da lista para um novo tópico seja atômica — sem risco de duas threads criarem listas diferentes para o mesmo tópico ao mesmo tempo.

---

## 9. Ciclo de Vida Completo — Passo a Passo

### Fase 1: Inicialização

```
1. Broker é iniciado → ServerSocket escutando na porta 5555
2. Sensor (temp_01) inicia → GUI exibida, sem conexão
3. Cliente (cliente_01) inicia → GUI exibida, sem conexão
```

### Fase 2: Conexão dos Sensores

```
4. Usuário clica "Conectar" no Sensor
5. Sensor: new Socket("localhost", 5555)        → TCP conectado
6. Broker: accept() retorna → cria ManipuladorConexao #1 em nova thread
7. Sensor: saida.println("REGISTER_SENSOR|temp_01|temperatura|°C")
8. Broker: recebe, executa registrarSensor()
   → topicSensores.get("temperatura").add("temp_01")
   → sensorSaidas.put("temp_01", saidaDoSensor)
9. Broker: saida.println("ACK|Sensor temp_01 registrado em 'temperatura'")
10. Sensor: thread leitor recebe ACK → exibe no log
```

### Fase 3: Conexão do Cliente e Assinatura

```
11. Usuário clica "Conectar" no Cliente
12. Cliente: new Socket("localhost", 5555) → TCP conectado
13. Broker: accept() → cria ManipuladorConexao #2
14. Cliente clica "Listar Tópicos"
15. Cliente: saida.println("GET_TOPICS")
16. Broker: executa listarTopicos() → monta string "TOPICS|temperatura:temp_01;"
17. Broker: saida.println("TOPICS|temperatura:temp_01;")
18. Cliente: thread escutarBroker recebe → parseTopicos() → atualizarPainelTopicos()
    → checkbox "🌡️ TEMPERATURA" aparece na GUI
19. Usuário marca o checkbox e clica "Aplicar Assinaturas"
20. Cliente: saida.println("SUBSCRIBE|cliente_01|temperatura")
21. Broker: executa assinarTopicos()
    → topicAssinantes.get("temperatura").add(new ClienteConn(saida, "cliente_01"))
22. Broker: saida.println("ACK|Assinado: temperatura")
```

### Fase 4: Publicação de Alerta

```
23. Usuário move o slider do Sensor para 110°C (acima do máximo de 100°C)
24. Sensor: slider.getValueIsAdjusting() == false → verificarEPublicar()
25. Sensor: detectarAlerta() retorna "ALERTA_MAX"
26. Sensor: "ALERTA_MAX" ≠ ultimoAlerta ("NORMAL") → publica
    saida.println("PUBLISH|temp_01|temperatura|110.0|°C|ALERTA_MAX")
27. ultimoAlerta = "ALERTA_MAX"  (evita republicar)
28. Broker: ManipuladorConexao #1 recebe → publicarMensagem()
    → busca topicAssinantes.get("temperatura") = [ClienteConn(cliente_01)]
    → cc.saida.println("MESSAGE|temperatura|temp_01|110.0|°C|ALERTA_MAX|14:32:07")
29. Cliente: thread escutarBroker recebe → processarMensagemBroker()
    → alerta == "ALERTA_MAX" → cor = C_RED, negrito = true
    → SwingUtilities.invokeLater(() -> adicionarFeed(msg, C_RED, "ALERTA_MAX"))
30. GUI do Cliente: linha vermelha e negrita aparece no feed
```

### Fase 5: Desconexão

```
31. Usuário clica "Desconectar" no Sensor
32. Sensor: saida.println("UNREGISTER_SENSOR|temp_01")
33. Sensor: socket.close()
34. Broker: readLine() retorna null (EOF) → sai do loop → finally:
    → desregistrarSensor("temp_01")
    → topicSensores.get("temperatura").remove("temp_01")
    → sensorSaidas.remove("temp_01")
```

---

*Projeto desenvolvido como trabalho da disciplina Programação Paralela e Distribuída — IFCE 2026.1*
