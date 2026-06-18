# Projeto MOM — IoT Message-Oriented Middleware

**Instituto Federal do Ceará — Engenharia de Computação**  
**Programação Paralela e Distribuída — 2026.1**  
**Prof. Cidcley T. de Souza**

---

## Descrição

Implementação de uma rede de Sensores IoT comunicando-se com Clientes através de um
**Broker** central, utilizando o padrão **Publish / Subscribe** (inspirado no JMS/ActiveMQ
dos exemplos da disciplina), desenvolvido do zero em **Java puro** (Swing + Sockets TCP).

---

## Arquitetura

```
┌─────────────┐    TCP / Protocolo MOM    ┌───────────────────┐    TCP / Protocolo MOM    ┌─────────────┐
│  Sensor GUI  │  ──── PUBLISH ─────────► │   BROKER SERVER   │  ──── MESSAGE ─────────► │ Cliente GUI │
│  (Sensor)    │                          │    (Broker)        │                          │ (Cliente)   │
└─────────────┘                          └───────────────────┘                          └─────────────┘
```

### Componentes

| Arquivo            | Função |
|--------------------|--------|
| `src/Broker.java`  | Servidor TCP multithreaded. Gerencia tópicos, assinaturas e roteamento de mensagens. |
| `src/Sensor.java`  | GUI do Sensor. Publica alertas ao Broker quando limites são atingidos. |
| `src/Cliente.java` | GUI do Cliente. Assina tópicos e exibe mensagens em tempo real. |

---

## Protocolo de Mensagens (texto por linha sobre TCP)

Os campos são separados pelo caractere `|`.

| Direção            | Formato                                               | Descrição |
|--------------------|-------------------------------------------------------|-----------|
| Sensor → Broker    | `REGISTER_SENSOR\|id\|topico\|unidade`                | Registra o sensor em um tópico |
| Sensor → Broker    | `UNREGISTER_SENSOR\|id`                               | Remove o sensor |
| Sensor → Broker    | `PUBLISH\|id\|topico\|valor\|unidade\|alerta`         | Publica leitura com alerta |
| Cliente → Broker   | `GET_TOPICS`                                          | Solicita lista de tópicos |
| Cliente → Broker   | `SUBSCRIBE\|clienteId\|topico1\|topico2\|...`         | Assina tópicos |
| Cliente → Broker   | `UNSUBSCRIBE\|clienteId\|topico1\|...`                | Cancela assinatura |
| Broker → qualquer  | `ACK\|mensagem`                                       | Confirmação |
| Broker → Cliente   | `TOPICS\|topico1:sensor1,sensor2;topico2:sensor3;`    | Lista de tópicos disponíveis |
| Broker → Cliente   | `MESSAGE\|topico\|sensorId\|valor\|unidade\|alerta\|hora` | Mensagem de alerta |

---

## Paralelismo

O projeto utiliza **multithreading** como mecanismo de paralelismo:

- **Broker**: cada conexão TCP aceita gera uma nova `Thread` (classe `ManipuladorConexao`),
  permitindo atender múltiplos sensores e clientes simultaneamente.
- **Sensor**: uma thread separada (`leitor`) aguarda respostas do Broker em background,
  sem bloquear a interface gráfica (Swing EDT).
- **Cliente**: uma thread separada (`escutarBroker`) recebe mensagens em tempo real,
  despachando para a EDT via `SwingUtilities.invokeLater()`.

---

## Requisitos

- Java JDK 11 ou superior
- Nenhuma dependência externa (apenas bibliotecas padrão do Java)

---

## Como Compilar e Executar

### 1. Compilar (apenas uma vez)

**PowerShell:**
```powershell
.\compilar.bat
```
**Cmd / Prompt:**
```
compilar.bat
```
Ou diretamente com javac:
```
javac -encoding UTF-8 -d bin src\Broker.java src\Sensor.java src\Cliente.java
```

### 2. Iniciar o Broker
**PowerShell:** `.\broker.bat` &nbsp;&nbsp;|&nbsp;&nbsp; **Cmd:** `broker.bat`
- Defina o **Host** e **Porta** (padrão: `0.0.0.0:5555`)
- Clique em **▶ Iniciar Broker**

### 3. Iniciar Sensor(es)
**PowerShell:** `.\sensor.bat` &nbsp;&nbsp;|&nbsp;&nbsp; **Cmd:** `sensor.bat`
- Escolha o **Tipo** (Temperatura / Umidade / Velocidade)
- Informe um **ID único** (ex: `temp_01`, `temp_02`, `umidade_01`)
- Informe o **Host** e **Porta** do Broker
- Clique em **🔗 Conectar**
- Ajuste o **Valor** com o slider ou spinner
- Configure os **Limites Mínimo e Máximo**
- O sensor publica automaticamente ao cruzar os limites

### 4. Iniciar Cliente(s)
**PowerShell:** `.\cliente.bat` &nbsp;&nbsp;|&nbsp;&nbsp; **Cmd:** `cliente.bat`
- Informe um **ID único**, **Host** e **Porta** do Broker
- Clique em **🔗 Conectar**
- Clique em **🔍 Listar Tópicos** para ver os tópicos disponíveis
- Marque os tópicos desejados e clique em **✅ Aplicar Assinaturas**
- As mensagens chegam em tempo real no **Feed**

> É possível abrir múltiplas instâncias de `sensor.bat` e `cliente.bat` simultaneamente.

---

## Tipos de Sensor

| Tipo         | Tópico        | Unidade | Emoji |
|--------------|---------------|---------|-------|
| Temperatura  | `temperatura` | °C      | 🌡️   |
| Umidade      | `umidade`     | %       | 💧    |
| Velocidade   | `velocidade`  | km/h    | 💨    |

---

## Tipos de Alerta

| Alerta       | Cor no Cliente | Significado |
|--------------|----------------|-------------|
| `NORMAL`     | 🟢 Verde       | Valor dentro dos limites |
| `ALERTA_MAX` | 🔴 Vermelho    | Valor ultrapassou o limite máximo |
| `ALERTA_MIN` | 🔵 Azul        | Valor caiu abaixo do limite mínimo |
