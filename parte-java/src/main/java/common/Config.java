package common;
/**
 * Configuración centralizada del sistema distribuido.
 * @author Sistema Distribuido IA
 */
public class Config {
    
    // ========== SERVIDORES ==========
    
    // Servidor de Detección (recibe eventos de cámaras)
    public static final String DETECTION_SERVER_HOST = "0.0.0.0";
    public static final int DETECTION_SERVER_PORT = 7000;
    
    // Servidor de Entrenamiento
    public static final String TRAINING_SERVER_HOST = "0.0.0.0";
    public static final int TRAINING_SERVER_PORT = 6000;
    
    // Servidor de Video
    public static final String VIDEO_SERVER_HOST = "0.0.0.0";
    public static final int VIDEO_SERVER_PORT = 8000;
    
    // ========== CLIENTE WATCHER ==========
    
    // Intervalo de actualización del cliente vigilante (milisegundos)
    public static final int WATCHER_REFRESH_INTERVAL_MS = 3000; // 3 segundos
    
    // Máximo de detecciones a mostrar en GUI
    public static final int MAX_DETECTIONS_DISPLAY = 100;
    
    // ========== SISTEMA ==========
    
    // Habilitar simulador de cámaras (para pruebas sin Python)
    public static final boolean ENABLE_SIMULATOR = true;
    
    // Directorio de imágenes de detecciones
    public static final String IMAGES_DIR = "images";
    
    // Directorio de modelos
    public static final String MODELS_DIR = "models";
    
    // ========== RED ==========
    
    // Timeout de conexión (milisegundos)
    public static final int CONNECTION_TIMEOUT_MS = 5000;
    
    // Reintentos de conexión
    public static final int MAX_CONNECTION_RETRIES = 3;
    
    // ========== PARA DESPLIEGUE EN CLUSTER ==========
    
    /**
     * Para desplegar en múltiples máquinas, cambiar las IPs aquí.
     * Ejemplo en LAN:
     * - PC1 (192.168.1.100): DetectionServer + Python cameras
     * - PC2 (192.168.1.101): TrainingServer
     * - PC3 (192.168.1.102): WatcherClient
     */
    
    // Si estás en la misma máquina, usa "localhost" o "127.0.0.1"
    // Si estás en red LAN, usa la IP real de la máquina servidor
    public static final String DETECTION_SERVER_CONNECT_HOST = "localhost";
    public static final String TRAINING_SERVER_CONNECT_HOST = "localhost";
    public static final String VIDEO_SERVER_CONNECT_HOST = "localhost";
}