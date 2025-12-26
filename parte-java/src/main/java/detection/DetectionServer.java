package detection;

import common.Config;
import common.Protocol;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Servidor de detección que recibe eventos de cámaras Python
 * y los sirve a clientes Watcher.
 * 
 * Protocolo JSON:
 * - Cliente Python envía: {"type": "ADD_DETECTION", "camera_name": ..., "label": ..., ...}
 * - Cliente Watcher pide: {"type": "GET_DETECTIONS"}
 * - Servidor responde: {"type": "DETECTIONS", "items": [...]}
 */
public class DetectionServer {

    private final DetectionLog log = new DetectionLog();
    private volatile boolean running = true;

    public static void main(String[] args) {
        DetectionServer server = new DetectionServer();
        server.start();
    }

    public void start() {
        // Hilo simulador opcional (para pruebas sin Python)
        if (Config.ENABLE_SIMULATOR) {
            Thread simulatorThread = new Thread(new CameraSimulator(log), "CameraSimulator");
            simulatorThread.setDaemon(true);
            simulatorThread.start();
            System.out.println("Simulador de cámaras activado (modo prueba)");
        }

        try (ServerSocket serverSocket = new ServerSocket(Config.DETECTION_SERVER_PORT)) {
            System.out.println("═══════════════════════════════════════════════════════");
            System.out.println("  DetectionServer v2.0 - Sistema Distribuido IA");
            System.out.println("═══════════════════════════════════════════════════════");
            System.out.println("  Puerto: " + Config.DETECTION_SERVER_PORT);
            System.out.println("  Esperando conexiones...");
            System.out.println("═══════════════════════════════════════════════════════\n");

            while (running) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("[" + getCurrentTime() + "] Nueva conexión desde " + 
                                   clientSocket.getRemoteSocketAddress());
                
                Thread t = new Thread(
                    new ClientHandler(clientSocket, log),
                    "ClientHandler-" + clientSocket.getPort()
                );
                t.start();
            }
        } catch (IOException e) {
            System.err.println("Error en DetectionServer: " + e.getMessage());
            e.printStackTrace();
        }

        System.out.println("DetectionServer detenido.");
    }

    private static String getCurrentTime() {
        return DateTimeFormatter.ISO_LOCAL_TIME.format(Instant.now());
    }

    // ============== MANEJADOR DE CLIENTES ==============
    
    private static class ClientHandler implements Runnable {
        private final Socket socket;
        private final DetectionLog log;

        public ClientHandler(Socket socket, DetectionLog log) {
            this.socket = socket;
            this.log = log;
        }

        @Override
        public void run() {
            try {
                while (true) {
                    JSONObject msg = Protocol.recvMessage(socket);
                    
                    if (msg == null) {
                        System.out.println("[" + getCurrentTime() + "] Cliente desconectado: " + 
                                           socket.getRemoteSocketAddress());
                        break;
                    }
                    
                    handleMessage(msg);
                }
            } catch (IOException e) {
                System.out.println("[" + getCurrentTime() + "] Error con cliente: " + e.getMessage());
            } finally {
                try {
                    socket.close();
                } catch (IOException ignored) {}
            }
        }

        private void handleMessage(JSONObject msg) throws IOException {
            String type = msg.optString("type", "UNKNOWN");
            
            switch (type) {
                case "ADD_DETECTION":
                    handleAddDetection(msg);
                    break;
                    
                case "GET_DETECTIONS":
                    handleGetDetections();
                    break;
                    
                case "GET_DETECTIONS_FILTERED":
                    handleGetDetectionsFiltered(msg);
                    break;
                    
                case "CLEAR_DETECTIONS":
                    handleClearDetections();
                    break;
                    
                case "BYE":
                    // Cliente se despide
                    break;
                    
                default:
                    JSONObject error = Protocol.createError("Comando desconocido: " + type);
                    Protocol.sendMessage(socket, error);
            }
        }

        private void handleAddDetection(JSONObject msg) throws IOException {
            try {
                String cameraName = msg.getString("camera_name");
                String label = msg.getString("label");
                double confidence = msg.getDouble("confidence");
                String timestampIso = msg.getString("timestamp_iso");
                String imagePath = msg.optString("image_path", "");

                DetectionEvent event = new DetectionEvent(
                    cameraName, label, confidence, timestampIso, imagePath
                );
                
                log.add(event);
                
                System.out.println(String.format(
                    "[%s] DETECCIÓN: cam=%s label=%s conf=%.2f",
                    getCurrentTime(), cameraName, label, confidence
                ));
                
                JSONObject response = Protocol.createMessage("ACK");
                Protocol.sendMessage(socket, response);
                
            } catch (Exception e) {
                JSONObject error = Protocol.createError("Error al agregar detección: " + e.getMessage());
                Protocol.sendMessage(socket, error);
            }
        }

        private void handleGetDetections() throws IOException {
            List<DetectionEvent> events = log.snapshot();
            
            JSONArray itemsArray = new JSONArray();
            for (DetectionEvent ev : events) {
                JSONObject item = new JSONObject();
                item.put("camera_name", ev.getCameraName());
                item.put("label", ev.getLabel());
                item.put("confidence", ev.getConfidence());
                item.put("timestamp_iso", ev.getTimestampIso());
                item.put("image_path", ev.getImagePath());
                itemsArray.put(item);
            }
            
            JSONObject response = Protocol.createMessage("DETECTIONS");
            response.put("items", itemsArray);
            response.put("count", events.size());
            
            Protocol.sendMessage(socket, response);
        }

        private void handleGetDetectionsFiltered(JSONObject msg) throws IOException {
            String filterCamera = msg.optString("camera", null);
            String filterLabel = msg.optString("label", null);
            
            List<DetectionEvent> events = log.snapshotFiltered(filterCamera, filterLabel);
            
            JSONArray itemsArray = new JSONArray();
            for (DetectionEvent ev : events) {
                JSONObject item = new JSONObject();
                item.put("camera_name", ev.getCameraName());
                item.put("label", ev.getLabel());
                item.put("confidence", ev.getConfidence());
                item.put("timestamp_iso", ev.getTimestampIso());
                item.put("image_path", ev.getImagePath());
                itemsArray.put(item);
            }
            
            JSONObject response = Protocol.createMessage("DETECTIONS");
            response.put("items", itemsArray);
            response.put("count", events.size());
            
            Protocol.sendMessage(socket, response);
        }

        private void handleClearDetections() throws IOException {
            int removed = log.clear();
            
            JSONObject response = Protocol.createMessage("ACK");
            response.put("removed", removed);
            
            Protocol.sendMessage(socket, response);
            System.out.println("[" + getCurrentTime() + "] Log limpiado: " + removed + " detecciones eliminadas");
        }
    }

    // ============== SIMULADOR DE CÁMARAS ==============
    
    private static class CameraSimulator implements Runnable {
        private final DetectionLog log;
        private final String[] OBJECTS = {"persona", "carro", "gato", "perro", "bicicleta"};
        private int counter = 0;

        public CameraSimulator(DetectionLog log) {
            this.log = log;
        }

        @Override
        public void run() {
            System.out.println("[Simulador] Generando detecciones cada 5 segundos...\n");
            
            while (true) {
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    return;
                }
                
                counter++;
                String timestamp = DateTimeFormatter.ISO_INSTANT.format(Instant.now());
                String camera = "cam" + (1 + counter % 3); // Rotar entre cam1, cam2, cam3
                String object = OBJECTS[counter % OBJECTS.length];
                
                DetectionEvent ev = new DetectionEvent(
                    camera,
                    object,
                    0.85 + (Math.random() * 0.15), // Confianza entre 0.85 y 1.0
                    timestamp,
                    "images/" + camera + "_" + counter + ".jpg"
                );
                
                log.add(ev);
                System.out.println(String.format(
                    "[%s] Simulador: cam=%s detectó %s",
                    getCurrentTime(), camera, object
                ));
            }
        }
    }
}