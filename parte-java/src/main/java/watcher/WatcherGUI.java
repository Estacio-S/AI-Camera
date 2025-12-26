package watcher;

import common.Config;
import common.Protocol;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.IOException;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Cliente Vigilante con interfaz gráfica que muestra detecciones en tiempo real.
 * @author Sistema Distribuido IA
 */
public class WatcherGUI extends JFrame {

    private JTable table;
    private DefaultTableModel tableModel;
    private JLabel statusLabel;
    private JLabel countLabel;
    private JButton refreshButton;
    private JButton clearButton;
    private JComboBox<String> cameraFilter;
    private JComboBox<String> labelFilter;
    private Timer autoRefreshTimer;
    
    private static final String[] COLUMN_NAMES = {
        "#", "Cámara", "Objeto", "Confianza", "Fecha/Hora", "Imagen"
    };

    public WatcherGUI() {
        super("Cliente Vigilante - Sistema Distribuido IA");
        initComponents();
        setupAutoRefresh();
        refreshDetections();
    }

    private void initComponents() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1000, 600);
        setLocationRelativeTo(null);

        // Panel superior con filtros y controles
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        
        // Botones
        refreshButton = new JButton("🔄 Actualizar");
        refreshButton.addActionListener(e -> refreshDetections());
        
        clearButton = new JButton("🗑️ Limpiar Log");
        clearButton.addActionListener(e -> clearDetections());
        
        // Filtros
        topPanel.add(new JLabel("Cámara:"));
        cameraFilter = new JComboBox<>(new String[]{"Todas"});
        cameraFilter.addActionListener(e -> refreshDetections());
        topPanel.add(cameraFilter);
        
        topPanel.add(Box.createHorizontalStrut(10));
        topPanel.add(new JLabel("Objeto:"));
        labelFilter = new JComboBox<>(new String[]{"Todos"});
        labelFilter.addActionListener(e -> refreshDetections());
        topPanel.add(labelFilter);
        
        topPanel.add(Box.createHorizontalStrut(20));
        topPanel.add(refreshButton);
        topPanel.add(clearButton);

        // Tabla de detecciones
        tableModel = new DefaultTableModel(COLUMN_NAMES, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        
        table = new JTable(tableModel);
        table.setRowHeight(25);
        table.getColumnModel().getColumn(0).setPreferredWidth(50);  // #
        table.getColumnModel().getColumn(1).setPreferredWidth(100); // Cámara
        table.getColumnModel().getColumn(2).setPreferredWidth(150); // Objeto
        table.getColumnModel().getColumn(3).setPreferredWidth(100); // Confianza
        table.getColumnModel().getColumn(4).setPreferredWidth(180); // Fecha/Hora
        table.getColumnModel().getColumn(5).setPreferredWidth(300); // Imagen
        
        JScrollPane scrollPane = new JScrollPane(table);

        // Panel inferior con estado
        JPanel bottomPanel = new JPanel(new BorderLayout());
        bottomPanel.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        
        statusLabel = new JLabel("Estado: Conectando...");
        countLabel = new JLabel("Detecciones: 0");
        countLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        
        bottomPanel.add(statusLabel, BorderLayout.WEST);
        bottomPanel.add(countLabel, BorderLayout.EAST);

        // Layout principal
        setLayout(new BorderLayout());
        add(topPanel, BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);
        add(bottomPanel, BorderLayout.SOUTH);
    }

    private void setupAutoRefresh() {
        autoRefreshTimer = new Timer(Config.WATCHER_REFRESH_INTERVAL_MS, e -> {
            refreshDetections();
        });
        autoRefreshTimer.start();
    }

    private void refreshDetections() {
        SwingUtilities.invokeLater(() -> {
            statusLabel.setText("Estado: Actualizando...");
            statusLabel.setForeground(Color.BLUE);
        });

        new Thread(() -> {
            try {
                JSONObject request = Protocol.createMessage("GET_DETECTIONS");
                
                try (Socket socket = new Socket(
                        Config.DETECTION_SERVER_CONNECT_HOST, 
                        Config.DETECTION_SERVER_PORT)) {
                    
                    Protocol.sendMessage(socket, request);
                    JSONObject response = Protocol.recvMessage(socket);
                    
                    if (response != null && "DETECTIONS".equals(response.optString("type"))) {
                        updateTable(response.getJSONArray("items"));
                        int count = response.optInt("count", 0);
                        
                        SwingUtilities.invokeLater(() -> {
                            statusLabel.setText("Estado: Conectado ✓");
                            statusLabel.setForeground(new Color(0, 128, 0));
                            countLabel.setText("Detecciones: " + count);
                        });
                    }
                }
            } catch (IOException ex) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Estado: Error de conexión ✗");
                    statusLabel.setForeground(Color.RED);
                    JOptionPane.showMessageDialog(
                        WatcherGUI.this,
                        "No se puede conectar al servidor:\n" + ex.getMessage(),
                        "Error de Conexión",
                        JOptionPane.ERROR_MESSAGE
                    );
                });
            }
        }).start();
    }

    private void updateTable(JSONArray items) {
        SwingUtilities.invokeLater(() -> {
            // Limpiar tabla
            tableModel.setRowCount(0);
            
            // Agregar filas
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                
                String cameraName = item.optString("camera_name", "?");
                String label = item.optString("label", "?");
                double confidence = item.optDouble("confidence", 0.0);
                String timestampIso = item.optString("timestamp_iso", "");
                String imagePath = item.optString("image_path", "");
                
                // Formatear timestamp
                String formattedTime = formatTimestamp(timestampIso);
                
                // Formatear confianza
                String confidenceStr = String.format("%.1f%%", confidence * 100);
                
                Object[] row = {
                    i + 1,
                    cameraName,
                    label,
                    confidenceStr,
                    formattedTime,
                    imagePath
                };
                
                tableModel.addRow(row);
            }
            
            // Scroll al final
            if (tableModel.getRowCount() > 0) {
                table.scrollRectToVisible(table.getCellRect(tableModel.getRowCount() - 1, 0, true));
            }
        });
    }

    private String formatTimestamp(String isoTimestamp) {
        try {
            // Formato simple: mostrar fecha y hora
            if (isoTimestamp.contains("T")) {
                String[] parts = isoTimestamp.split("T");
                String date = parts[0];
                String time = parts[1].substring(0, 8); // HH:MM:SS
                return date + " " + time;
            }
            return isoTimestamp;
        } catch (Exception e) {
            return isoTimestamp;
        }
    }

    private void clearDetections() {
        int confirm = JOptionPane.showConfirmDialog(
            this,
            "¿Está seguro de que desea limpiar todas las detecciones?",
            "Confirmar Limpieza",
            JOptionPane.YES_NO_OPTION,
            JOptionPane.WARNING_MESSAGE
        );
        
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        
        new Thread(() -> {
            try {
                JSONObject request = Protocol.createMessage("CLEAR_DETECTIONS");
                
                try (Socket socket = new Socket(
                        Config.DETECTION_SERVER_CONNECT_HOST, 
                        Config.DETECTION_SERVER_PORT)) {
                    
                    Protocol.sendMessage(socket, request);
                    JSONObject response = Protocol.recvMessage(socket);
                    
                    if (response != null && "ACK".equals(response.optString("type"))) {
                        int removed = response.optInt("removed", 0);
                        SwingUtilities.invokeLater(() -> {
                            JOptionPane.showMessageDialog(
                                WatcherGUI.this,
                                "Se eliminaron " + removed + " detecciones.",
                                "Limpieza Exitosa",
                                JOptionPane.INFORMATION_MESSAGE
                            );
                            refreshDetections();
                        });
                    }
                }
            } catch (IOException ex) {
                SwingUtilities.invokeLater(() -> {
                    JOptionPane.showMessageDialog(
                        WatcherGUI.this,
                        "Error al limpiar detecciones:\n" + ex.getMessage(),
                        "Error",
                        JOptionPane.ERROR_MESSAGE
                    );
                });
            }
        }).start();
    }

    @Override
    public void dispose() {
        if (autoRefreshTimer != null) {
            autoRefreshTimer.stop();
        }
        super.dispose();
    }

    public static void main(String[] args) {
        // Configurar Look and Feel del sistema
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            e.printStackTrace();
        }
        
        SwingUtilities.invokeLater(() -> {
            WatcherGUI gui = new WatcherGUI();
            gui.setVisible(true);
        });
    }
}