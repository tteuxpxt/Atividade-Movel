import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class JogoDaVelhaServidor {
    private static final int PORT = 5000;
    private static final ExecutorService threadPool = Executors.newCachedThreadPool();
    private static final Map<String, SalaJogo> salas = new ConcurrentHashMap<>();
    private static final Queue<JogadorHandler> jogadoresEsperando = new ConcurrentLinkedQueue<>();
    
    public static void main(String[] args) {
        System.out.println("=== SERVIDOR JOGO DA VELHA ===");
        System.out.println("[SERVER] Iniciando na porta " + PORT);
        
        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            System.out.println("[SERVER] Servidor pronto! Aguardando jogadores...\n");
            
            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("[SERVER] Nova conexão: " + clientSocket.getInetAddress());
                
                JogadorHandler jogador = new JogadorHandler(clientSocket);
                threadPool.execute(jogador);
            }
        } catch (IOException e) {
            System.err.println("[SERVER] Erro: " + e.getMessage());
        }
    }
    
    public static synchronized void adicionarJogadorFila(JogadorHandler jogador) {
        jogadoresEsperando.offer(jogador);
        System.out.println("[MATCHMAKING] " + jogador.getNome() + " entrou na fila");
        
        if (jogadoresEsperando.size() >= 2) {
            JogadorHandler jogador1 = jogadoresEsperando.poll();
            JogadorHandler jogador2 = jogadoresEsperando.poll();
            
            String salaId = "sala_" + System.currentTimeMillis();
            SalaJogo sala = new SalaJogo(salaId, jogador1, jogador2);
            salas.put(salaId, sala);
            
            threadPool.execute(sala);
        }
    }
}

class SalaJogo implements Runnable {
    private final String id;
    private final JogadorHandler jogadorX;
    private final JogadorHandler jogadorO;
    private final char[][] tabuleiro;
    private char jogadorAtual;
    private boolean jogoAtivo;
    
    public SalaJogo(String id, JogadorHandler j1, JogadorHandler j2) {
        this.id = id;
        this.jogadorX = j1;
        this.jogadorO = j2;
        this.tabuleiro = new char[3][3];
        this.jogadorAtual = 'X';
        this.jogoAtivo = true;
        
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                tabuleiro[i][j] = ' ';
            }
        }
        
        jogadorX.setSala(this);
        jogadorO.setSala(this);
        jogadorX.setSimbolo('X');
        jogadorO.setSimbolo('O');
    }
    
    @Override
    public void run() {
        System.out.println("[SALA-" + id + "] Partida iniciada!");
        System.out.println("  X: " + jogadorX.getNome());
        System.out.println("  O: " + jogadorO.getNome());
        
        jogadorX.enviar("=== JOGO DA VELHA ===");
        jogadorO.enviar("=== JOGO DA VELHA ===");
        
        jogadorX.enviar("Você é o jogador X");
        jogadorO.enviar("Você é o jogador O");
        
        jogadorX.enviar("Adversário: " + jogadorO.getNome());
        jogadorO.enviar("Adversário: " + jogadorX.getNome());
        
        enviarTabuleiro();
        notificarTurno();
    }
    
    public synchronized boolean fazerJogada(char simbolo, int posicao) {
        if (!jogoAtivo) {
            return false;
        }
        
        if (simbolo != jogadorAtual) {
            return false; 
        }
        
        int linha = (posicao - 1) / 3;
        int coluna = (posicao - 1) % 3;
        
        if (linha < 0 || linha > 2 || coluna < 0 || coluna > 2) {
            return false;
        }
        
        if (tabuleiro[linha][coluna] != ' ') {
            return false; 
        }
        
        tabuleiro[linha][coluna] = simbolo;
        
        String msg = jogadorAtual + " jogou na posição " + posicao;
        System.out.println("[SALA-" + id + "] " + msg);
        broadcast(msg);
        
        enviarTabuleiro();
        
        if (verificarVitoria(simbolo)) {
            jogoAtivo = false;
            String nomeVencedor = (simbolo == 'X') ? jogadorX.getNome() : jogadorO.getNome();
            broadcast("\n🎉 " + nomeVencedor + " VENCEU! \n");
            System.out.println("[SALA-" + id + "] Vencedor: " + nomeVencedor);
            encerrarPartida();
            return true;
        }
        
        if (verificarEmpate()) {
            jogoAtivo = false;
            broadcast("\n  EMPATE! \n");
            System.out.println("[SALA-" + id + "] Empate!");
            encerrarPartida();
            return true;
        }
        
        jogadorAtual = (jogadorAtual == 'X') ? 'O' : 'X';
        notificarTurno();
        
        return true;
    }
    
    private boolean verificarVitoria(char simbolo) {
        for (int i = 0; i < 3; i++) {
            if (tabuleiro[i][0] == simbolo && 
                tabuleiro[i][1] == simbolo && 
                tabuleiro[i][2] == simbolo) {
                return true;
            }
        }
        
        for (int j = 0; j < 3; j++) {
            if (tabuleiro[0][j] == simbolo && 
                tabuleiro[1][j] == simbolo && 
                tabuleiro[2][j] == simbolo) {
                return true;
            }
        }
        
        // Verifica diagonais
        if (tabuleiro[0][0] == simbolo && 
            tabuleiro[1][1] == simbolo && 
            tabuleiro[2][2] == simbolo) {
            return true;
        }
        
        if (tabuleiro[0][2] == simbolo && 
            tabuleiro[1][1] == simbolo && 
            tabuleiro[2][0] == simbolo) {
            return true;
        }
        
        return false;
    }
    
    private boolean verificarEmpate() {
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (tabuleiro[i][j] == ' ') {
                    return false;
                }
            }
        }
        return true;
    }
    
    private void enviarTabuleiro() {
        StringBuilder sb = new StringBuilder();
        sb.append("\n+---+---+---+\n");
        
        for (int i = 0; i < 3; i++) {
            sb.append("|");
            for (int j = 0; j < 3; j++) {
                char c = tabuleiro[i][j];
                String conteudo;
                if (c == ' ') {
                    conteudo = String.valueOf(i * 3 + j + 1);
                } else if (c == 'X') {
                    conteudo = "X";
                } else {
                    conteudo = "O";
                }
                sb.append(" ").append(conteudo).append(" ");
                sb.append(j < 2 ? "|" : "");
            }
            sb.append("|\n");
            
            if (i < 2) {
                sb.append("+---+---+---+\n");
            }
        }
        
        sb.append("+---+---+---+\n");
        
        broadcast(sb.toString());
    }
    
    private void notificarTurno() {
        if (jogadorAtual == 'X') {
            jogadorX.enviar(">>> SUA VEZ! Digite a posição (1-9): ");
            jogadorO.enviar("Aguardando jogada do adversário...");
        } else {
            jogadorO.enviar(">>> SUA VEZ! Digite a posição (1-9): ");
            jogadorX.enviar("Aguardando jogada do adversário...");
        }
    }
    
    private void broadcast(String mensagem) {
        jogadorX.enviar(mensagem);
        jogadorO.enviar(mensagem);
    }
    
    private void encerrarPartida() {
        try {
            Thread.sleep(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        jogadorX.encerrar();
        jogadorO.encerrar();
    }
    
    public boolean isJogoAtivo() {
        return jogoAtivo;
    }
}

class JogadorHandler implements Runnable {
    private final Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private String nome;
    private char simbolo;
    private SalaJogo sala;
    
    public JogadorHandler(Socket socket) {
        this.socket = socket;
    }
    
    @Override
    public void run() {
        try {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);
            
            out.println("=== BEM-VINDO AO JOGO DA VELHA ===");
            out.println("Digite seu nome:");
            nome = in.readLine();
            
            if (nome == null || nome.trim().isEmpty()) {
                nome = "Jogador" + System.currentTimeMillis();
            }
            
            out.println("Olá, " + nome + "!");
            out.println("Procurando adversário...\n");
            
            JogoDaVelhaServidor.adicionarJogadorFila(this);
            
            String input;
            while (sala == null || sala.isJogoAtivo()) {
                if ((input = in.readLine()) != null) {
                    if (sala != null) {
                        processarJogada(input);
                    }
                }
            }
            
        } catch (IOException e) {
            System.out.println("[JOGADOR] " + nome + " desconectou");
        } finally {
            encerrar();
        }
    }
    
    private void processarJogada(String input) {
        try {
            int posicao = Integer.parseInt(input.trim());
            
            if (posicao < 1 || posicao > 9) {
                enviar("Posição inválida! Digite um número de 1 a 9:");
                return;
            }
            
            boolean jogadaValida = sala.fazerJogada(simbolo, posicao);
            
            if (!jogadaValida) {
                if (sala.isJogoAtivo()) {
                    enviar("Jogada inválida! Tente outra posição:");
                }
            }
            
        } catch (NumberFormatException e) {
            enviar("Digite apenas números de 1 a 9:");
        }
    }
    
    public void enviar(String mensagem) {
        if (out != null) {
            out.println(mensagem);
        }
    }
    
    public void encerrar() {
        try {
            if (socket != null) socket.close();
        } catch (IOException e) {
        }
    }
    
    public String getNome() {
        return nome;
    }
    
    public void setSimbolo(char simbolo) {
        this.simbolo = simbolo;
    }
    
    public void setSala(SalaJogo sala) {
        this.sala = sala;
    }
}