package common;

import org.json.JSONObject;
import java.io.*;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Protocolo de comunicación unificado compatible con Python.
 * Formato: [4 bytes length][JSON payload]
 * @author Sistema Distribuido IA
 */
public class Protocol {
    
    private static final int HEADER_SIZE = 4;
    
    /**
     * Envía un mensaje JSON por socket con framing.
     */
    public static void sendMessage(Socket socket, JSONObject message) throws IOException {
        byte[] jsonBytes = message.toString().getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(HEADER_SIZE + jsonBytes.length);
        
        // Header: 4 bytes con el tamaño (big-endian)
        buffer.putInt(jsonBytes.length);
        buffer.put(jsonBytes);
        
        OutputStream out = socket.getOutputStream();
        out.write(buffer.array());
        out.flush();
    }
    
    /**
     * Recibe exactamente n bytes del socket.
     */
    private static byte[] recvExact(InputStream in, int n) throws IOException {
        byte[] buffer = new byte[n];
        int totalRead = 0;
        
        while (totalRead < n) {
            int read = in.read(buffer, totalRead, n - totalRead);
            if (read == -1) {
                throw new IOException("Socket cerrado mientras se recibían datos");
            }
            totalRead += read;
        }
        
        return buffer;
    }
    
    /**
     * Recibe un mensaje JSON del socket.
     * Devuelve null si el peer cerró la conexión.
     */
    public static JSONObject recvMessage(Socket socket) throws IOException {
        InputStream in = socket.getInputStream();
        
        // Leer header (4 bytes)
        byte[] headerBytes = new byte[HEADER_SIZE];
        int firstRead = in.read(headerBytes);
        
        if (firstRead == -1) {
            return null; // Conexión cerrada
        }
        
        if (firstRead < HEADER_SIZE) {
            // Completar header
            byte[] remaining = recvExact(in, HEADER_SIZE - firstRead);
            System.arraycopy(remaining, 0, headerBytes, firstRead, remaining.length);
        }
        
        // Decodificar tamaño
        ByteBuffer buffer = ByteBuffer.wrap(headerBytes);
        int length = buffer.getInt();
        
        if (length == 0) {
            return new JSONObject();
        }
        
        if (length < 0 || length > 10_000_000) { // Límite de seguridad: 10MB
            throw new IOException("Tamaño de mensaje inválido: " + length);
        }
        
        // Leer payload
        byte[] jsonBytes = recvExact(in, length);
        String jsonString = new String(jsonBytes, StandardCharsets.UTF_8);
        
        return new JSONObject(jsonString);
    }
    
    /**
     * Crea un mensaje de tipo específico.
     */
    public static JSONObject createMessage(String type) {
        JSONObject msg = new JSONObject();
        msg.put("type", type);
        return msg;
    }
    
    /**
     * Crea un mensaje de error.
     */
    public static JSONObject createError(String errorMessage) {
        JSONObject msg = new JSONObject();
        msg.put("type", "ERROR");
        msg.put("message", errorMessage);
        return msg;
    }
}