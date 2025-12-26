package detection;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Log de detecciones thread-safe con funcionalidades de filtrado.
 * @author Sistema Distribuido IA
 */
public class DetectionLog {
    
    private final List<DetectionEvent> events = new ArrayList<>();

    /**
     * Agrega una nueva detección al log.
     */
    public synchronized void add(DetectionEvent event) {
        events.add(event);
    }

    /**
     * Devuelve una copia de todas las detecciones.
     */
    public synchronized List<DetectionEvent> snapshot() {
        return new ArrayList<>(events);
    }

    /**
     * Devuelve detecciones filtradas por cámara y/o etiqueta.
     * @param filterCamera Filtrar por nombre de cámara (null = no filtrar)
     * @param filterLabel Filtrar por etiqueta (null = no filtrar)
     */
    public synchronized List<DetectionEvent> snapshotFiltered(String filterCamera, String filterLabel) {
        return events.stream()
            .filter(ev -> filterCamera == null || ev.getCameraName().equals(filterCamera))
            .filter(ev -> filterLabel == null || ev.getLabel().equalsIgnoreCase(filterLabel))
            .collect(Collectors.toList());
    }

    /**
     * Devuelve las últimas N detecciones.
     */
    public synchronized List<DetectionEvent> snapshotLast(int n) {
        int size = events.size();
        int fromIndex = Math.max(0, size - n);
        return new ArrayList<>(events.subList(fromIndex, size));
    }

    /**
     * Limpia el log y devuelve cuántas detecciones había.
     */
    public synchronized int clear() {
        int count = events.size();
        events.clear();
        return count;
    }

    /**
     * Devuelve el número de detecciones.
     */
    public synchronized int size() {
        return events.size();
    }

    /**
     * Devuelve las cámaras únicas registradas.
     */
    public synchronized List<String> getUniqueCameras() {
        return events.stream()
            .map(DetectionEvent::getCameraName)
            .distinct()
            .sorted()
            .collect(Collectors.toList());
    }

    /**
     * Devuelve las etiquetas únicas detectadas.
     */
    public synchronized List<String> getUniqueLabels() {
        return events.stream()
            .map(DetectionEvent::getLabel)
            .distinct()
            .sorted()
            .collect(Collectors.toList());
    }
}