# detection/camera_worker.py
import threading
import socket
import time
from datetime import datetime
from pathlib import Path
from typing import Optional
import cv2
import numpy as np

from common.logging_utils import configure_logging
from common.config import CameraConfig
from common.protocol import send_message
from common import config
from detection.yolo_detector import create_detector

logger = configure_logging(__name__)

class CameraWorker(threading.Thread):
    """
    Hilo que captura video de una cámara y envía detecciones
    al DetectionServer via socket.
    """
    
    def __init__(
        self,
        camera: CameraConfig,
        detection_server_host: str,
        detection_server_port: int,
        use_yolo: bool = True,
        save_images: bool = True,
        stop_event: Optional[threading.Event] = None
    ):
        super().__init__(daemon=True)
        self.camera = camera
        self.detection_server_host = detection_server_host
        self.detection_server_port = detection_server_port
        self.use_yolo = use_yolo
        self.save_images = save_images
        self.stop_event = stop_event or threading.Event()
        
        # Crear detector
        self.detector = create_detector(use_yolo)
        
        # Directorio para imágenes
        self.images_dir = Path("images")
        self.images_dir.mkdir(exist_ok=True)
        
        # Estadísticas
        self.frames_processed = 0
        self.detections_sent = 0
    
    def run(self):
        """Bucle principal del worker."""
        logger.info(f"[{self.camera.name}] Iniciando worker...")
        
        # Abrir conexión con el servidor de detecciones
        try:
            server_socket = self._connect_to_server()
        except Exception as e:
            logger.error(f"[{self.camera.name}] No se pudo conectar al servidor: {e}")
            return
        
        # Abrir stream de video
        cap = self._open_video_stream()
        if cap is None:
            logger.error(f"[{self.camera.name}] No se pudo abrir el stream")
            return
        
        logger.info(f"[{self.camera.name}] Worker activo, procesando frames...")
        
        try:
            while not self.stop_event.is_set():
                ret, frame = cap.read()
                
                if not ret:
                    logger.warning(f"[{self.camera.name}] Error al leer frame")
                    time.sleep(1)
                    continue
                
                self.frames_processed += 1
                
                # Detectar objetos
                detections = self.detector.detect(frame)
                
                # Procesar cada detección
                for label, confidence, bbox in detections:
                    self._handle_detection(
                        frame, label, confidence, bbox, server_socket
                    )
                
                # Mostrar frame (opcional, para debug)
                if cv2.waitKey(1) & 0xFF == 27:  # ESC para salir
                    self.stop_event.set()
                
                # Control de tasa de frames
                time.sleep(0.033)  # ~30 FPS
                
        except Exception as e:
            logger.error(f"[{self.camera.name}] Error en el worker: {e}")
        finally:
            cap.release()
            server_socket.close()
            cv2.destroyAllWindows()
            logger.info(
                f"[{self.camera.name}] Worker detenido. "
                f"Frames: {self.frames_processed}, Detecciones: {self.detections_sent}"
            )
    
    def _connect_to_server(self) -> socket.socket:
        """Conecta al DetectionServer."""
        sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        sock.connect((self.detection_server_host, self.detection_server_port))
        logger.info(
            f"[{self.camera.name}] Conectado al DetectionServer "
            f"en {self.detection_server_host}:{self.detection_server_port}"
        )
        return sock
    
    def _open_video_stream(self) -> Optional[cv2.VideoCapture]:
        """Abre el stream de video."""
        # Si la URL es "webcam", usar cámara local
        if self.camera.rtsp_url.lower() == "webcam":
            cap = cv2.VideoCapture(0)
        else:
            cap = cv2.VideoCapture(self.camera.rtsp_url)
        
        if not cap.isOpened():
            return None
        
        logger.info(f"[{self.camera.name}] Stream abierto: {self.camera.rtsp_url}")
        return cap
    
    def _handle_detection(
        self,
        frame: np.ndarray,
        label: str,
        confidence: float,
        bbox: tuple,
        server_socket: socket.socket
    ):
        """Procesa y envía una detección al servidor."""
        timestamp = datetime.utcnow().isoformat()
        
        # Guardar imagen (opcional)
        image_path = ""
        if self.save_images:
            image_path = self._save_detection_image(frame, label, timestamp, bbox)
        
        # Crear mensaje de detección
        message = {
            "type": "ADD_DETECTION",
            "camera_name": self.camera.name,
            "label": label,
            "confidence": confidence,
            "timestamp_iso": timestamp,
            "image_path": image_path
        }
        
        # Enviar al servidor
        try:
            send_message(server_socket, message)
            self.detections_sent += 1
            logger.info(
                f"[{self.camera.name}] Detección enviada: {label} "
                f"(conf={confidence:.2f})"
            )
        except Exception as e:
            logger.error(f"[{self.camera.name}] Error al enviar detección: {e}")
    
    def _save_detection_image(
        self,
        frame: np.ndarray,
        label: str,
        timestamp: str,
        bbox: tuple
    ) -> str:
        """Guarda la imagen de la detección."""
        try:
            # Dibujar bounding box
            x, y, w, h = bbox
            frame_with_box = frame.copy()
            cv2.rectangle(frame_with_box, (x, y), (x + w, y + h), (0, 255, 0), 2)
            cv2.putText(
                frame_with_box,
                f"{label}",
                (x, y - 5),
                cv2.FONT_HERSHEY_SIMPLEX,
                0.5,
                (0, 255, 0),
                2
            )
            
            # Nombre de archivo
            timestamp_safe = timestamp.replace(":", "-").replace(".", "-")
            filename = f"{self.camera.name}_{label}_{timestamp_safe}.jpg"
            filepath = self.images_dir / filename
            
            # Guardar
            cv2.imwrite(str(filepath), frame_with_box)
            return str(filepath)
            
        except Exception as e:
            logger.error(f"[{self.camera.name}] Error al guardar imagen: {e}")
            return ""


class SimulatedCameraWorker(threading.Thread):
    """
    Worker simulado que envía detecciones aleatorias
    sin procesar video real. Útil para pruebas.
    """
    
    def __init__(
        self,
        camera_name: str,
        detection_server_host: str,
        detection_server_port: int,
        interval_seconds: float = 5.0,
        stop_event: Optional[threading.Event] = None
    ):
        super().__init__(daemon=True)
        self.camera_name = camera_name
        self.detection_server_host = detection_server_host
        self.detection_server_port = detection_server_port
        self.interval_seconds = interval_seconds
        self.stop_event = stop_event or threading.Event()
        
        self.objects = ["persona", "carro", "gato", "perro", "bicicleta", "moto"]
        self.counter = 0
    
    def run(self):
        """Envía detecciones simuladas periódicamente."""
        import random
        
        logger.info(f"[{self.camera_name}] Simulador iniciado (intervalo={self.interval_seconds}s)")
        
        try:
            sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            sock.connect((self.detection_server_host, self.detection_server_port))
            
            while not self.stop_event.is_set():
                self.counter += 1
                
                # Generar detección aleatoria
                label = random.choice(self.objects)
                confidence = 0.7 + random.random() * 0.3
                timestamp = datetime.utcnow().isoformat()
                
                message = {
                    "type": "ADD_DETECTION",
                    "camera_name": self.camera_name,
                    "label": label,
                    "confidence": confidence,
                    "timestamp_iso": timestamp,
                    "image_path": f"images/{self.camera_name}_{self.counter}.jpg"
                }
                
                send_message(sock, message)
                logger.info(f"[{self.camera_name}] Simulación #{self.counter}: {label}")
                
                time.sleep(self.interval_seconds)
                
        except Exception as e:
            logger.error(f"[{self.camera_name}] Error en simulador: {e}")
        finally:
            sock.close()
            logger.info(f"[{self.camera_name}] Simulador detenido")