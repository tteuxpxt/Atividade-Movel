import java.io.*;
import java.net.*;
import java.util.Scanner;

public class JogoDaVelhaCliente {
    private static final String SERVER_HOST = "localhost";
    private static final int SERVER_PORT = 5000;
    
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private volatile boolean running = true;
    
    public static void main(String[] args) {
        JogoDaVelhaCliente cliente = new JogoDaVelhaCliente();
        cliente.iniciar();
    }
    
    public void iniciar() {
        try {
            System.out.println("Conectando ao servidor...");
            socket = new Socket(SERVER_HOST, SERVER_PORT);
            
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);
            
            System.out.println("Conectado!\n");
            
            Thread receptorThread = new Thread(new ReceptorMensagens());
            receptorThread.start();
            
            enviarMensagens();
            
            receptorThread.join();
            
        } catch (IOException e) {
            System.err.println("Erro ao conectar: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            encerrar();
        }
    }
    
    private void enviarMensagens() {
        Scanner scanner = new Scanner(System.in);
        
        while (running && scanner.hasNextLine()) {
            String mensagem = scanner.nextLine();
            
            if (mensagem.equalsIgnoreCase("/sair") || mensagem.equalsIgnoreCase("/quit")) {
                running = false;
                break;
            }
            
            out.println(mensagem);
        }
        
        scanner.close();
    }
    
    private void encerrar() {
        running = false;
        
        try {
            if (out != null) out.close();
            if (in != null) in.close();
            if (socket != null) socket.close();
        } catch (IOException e) {
            System.err.println("Erro ao fechar conexão: " + e.getMessage());
        }
        
        System.out.println("\nConexão encerrada. Até logo!");
    }
    
    class ReceptorMensagens implements Runnable {
        @Override
        public void run() {
            try {
                String mensagem;
                while (running && (mensagem = in.readLine()) != null) {
                    System.out.println(mensagem);
                }
            } catch (IOException e) {
                if (running) {
                    System.err.println("Conexão perdida com o servidor.");
                }
            }
            running = false;
        }
    }
}