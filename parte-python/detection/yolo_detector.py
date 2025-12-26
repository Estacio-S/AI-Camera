# detection/yolo_detector.py
import cv2
import numpy as np
from pathlib import Path
from typing import List, Tuple
from common.logging_utils import configure_logging

logger = configure_logging(__name__)

class YOLODetector:
    """
    Detector de objetos usando YOLO (You Only Look Once).
    Utiliza YOLOv4-tiny para detección en tiempo real.
    """
    
    def __init__(
        self,
        config_path: str = "models/yolov4-tiny.cfg",
        weights_path: str = "models/yolov4-tiny.weights",
        names_path: str = "models/coco.names",
        confidence_threshold: float = 0.5,
        nms_threshold: float = 0.4
    ):
        """
        Inicializa el detector YOLO.
        
        Args:
            config_path: Ruta al archivo .cfg de YOLO
            weights_path: Ruta al archivo .weights
            names_path: Ruta al archivo con nombres de clases
            confidence_threshold: Umbral de confianza mínimo
            nms_threshold: Umbral para Non-Maximum Suppression
        """
        self.confidence_threshold = confidence_threshold
        self.nms_threshold = nms_threshold
        
        # Cargar nombres de clases
        self.classes = self._load_class_names(names_path)
        logger.info(f"Cargadas {len(self.classes)} clases desde {names_path}")
        
        # Cargar red YOLO
        try:
            self.net = cv2.dnn.readNetFromDarknet(config_path, weights_path)
            self.net.setPreferableBackend(cv2.dnn.DNN_BACKEND_OPENCV)
            self.net.setPreferableTarget(cv2.dnn.DNN_TARGET_CPU)
            
            # Obtener nombres de capas de salida
            layer_names = self.net.getLayerNames()
            self.output_layers = [layer_names[i - 1] for i in self.net.getUnconnectedOutLayers()]
            
            logger.info(f"Modelo YOLO cargado exitosamente desde {weights_path}")
        except Exception as e:
            logger.error(f"Error al cargar modelo YOLO: {e}")
            raise
    
    def _load_class_names(self, names_path: str) -> List[str]:
        """Carga los nombres de las clases desde archivo."""
        try:
            with open(names_path, 'r', encoding='utf-8') as f:
                return [line.strip() for line in f.readlines()]
        except FileNotFoundError:
            logger.warning(f"Archivo {names_path} no encontrado, usando clases por defecto")
            return ["object"]
    
    def detect(self, frame: np.ndarray) -> List[Tuple[str, float, Tuple[int, int, int, int]]]:
        """
        Detecta objetos en un frame.
        
        Args:
            frame: Frame de video (numpy array BGR)
        
        Returns:
            Lista de tuplas (label, confidence, bbox)
            donde bbox = (x, y, width, height)
        """
        height, width = frame.shape[:2]
        
        # Crear blob desde el frame
        blob = cv2.dnn.blobFromImage(
            frame, 
            1/255.0, 
            (416, 416),  # Tamaño de entrada YOLO
            swapRB=True, 
            crop=False
        )
        
        # Forward pass
        self.net.setInput(blob)
        outputs = self.net.forward(self.output_layers)
        
        # Procesar detecciones
        boxes = []
        confidences = []
        class_ids = []
        
        for output in outputs:
            for detection in output:
                scores = detection[5:]
                class_id = np.argmax(scores)
                confidence = scores[class_id]
                
                if confidence > self.confidence_threshold:
                    # Coordenadas del bounding box
                    center_x = int(detection[0] * width)
                    center_y = int(detection[1] * height)
                    w = int(detection[2] * width)
                    h = int(detection[3] * height)
                    
                    # Esquina superior izquierda
                    x = int(center_x - w / 2)
                    y = int(center_y - h / 2)
                    
                    boxes.append([x, y, w, h])
                    confidences.append(float(confidence))
                    class_ids.append(class_id)
        
        # Non-Maximum Suppression
        indices = cv2.dnn.NMSBoxes(
            boxes, 
            confidences, 
            self.confidence_threshold, 
            self.nms_threshold
        )
        
        # Construir resultado
        detections = []
        if len(indices) > 0:
            for i in indices.flatten():
                label = self.classes[class_ids[i]] if class_ids[i] < len(self.classes) else "unknown"
                confidence = confidences[i]
                bbox = tuple(boxes[i])
                detections.append((label, confidence, bbox))
        
        return detections
    
    def draw_detections(
        self, 
        frame: np.ndarray, 
        detections: List[Tuple[str, float, Tuple[int, int, int, int]]]
    ) -> np.ndarray:
        """
        Dibuja los bounding boxes y etiquetas en el frame.
        
        Args:
            frame: Frame original
            detections: Lista de detecciones
        
        Returns:
            Frame con anotaciones
        """
        output = frame.copy()
        
        for label, confidence, (x, y, w, h) in detections:
            # Dibujar rectángulo
            color = self._get_color_for_class(label)
            cv2.rectangle(output, (x, y), (x + w, y + h), color, 2)
            
            # Dibujar etiqueta
            text = f"{label}: {confidence:.2f}"
            (text_w, text_h), _ = cv2.getTextSize(text, cv2.FONT_HERSHEY_SIMPLEX, 0.5, 2)
            cv2.rectangle(output, (x, y - text_h - 10), (x + text_w, y), color, -1)
            cv2.putText(
                output, 
                text, 
                (x, y - 5), 
                cv2.FONT_HERSHEY_SIMPLEX, 
                0.5, 
                (255, 255, 255), 
                2
            )
        
        return output
    
    def _get_color_for_class(self, label: str) -> Tuple[int, int, int]:
        """Genera un color único para cada clase."""
        # Hash simple para color consistente
        hash_val = sum(ord(c) for c in label)
        np.random.seed(hash_val)
        color = tuple(np.random.randint(0, 255, 3).tolist())
        np.random.seed()  # Reset seed
        return color


class MockDetector:
    """
    Detector simulado para pruebas sin modelo YOLO.
    Genera detecciones aleatorias.
    """
    
    def __init__(self):
        self.classes = ["persona", "carro", "gato", "perro", "bicicleta", "moto"]
        logger.info("MockDetector inicializado (modo prueba)")
    
    def detect(self, frame: np.ndarray) -> List[Tuple[str, float, Tuple[int, int, int, int]]]:
        """Genera detecciones aleatorias."""
        import random
        
        # Probabilidad de detectar algo
        if random.random() < 0.3:  # 30% de probabilidad
            label = random.choice(self.classes)
            confidence = 0.7 + random.random() * 0.3  # Entre 0.7 y 1.0
            
            # Bounding box aleatorio
            h, w = frame.shape[:2]
            box_w = random.randint(50, 200)
            box_h = random.randint(50, 200)
            x = random.randint(0, max(1, w - box_w))
            y = random.randint(0, max(1, h - box_h))
            
            return [(label, confidence, (x, y, box_w, box_h))]
        
        return []
    
    def draw_detections(self, frame: np.ndarray, detections) -> np.ndarray:
        """Dibuja detecciones simuladas."""
        output = frame.copy()
        for label, confidence, (x, y, w, h) in detections:
            cv2.rectangle(output, (x, y), (x + w, y + h), (0, 255, 0), 2)
            text = f"{label}: {confidence:.2f}"
            cv2.putText(output, text, (x, y - 5), cv2.FONT_HERSHEY_SIMPLEX, 0.5, (0, 255, 0), 2)
        return output


def create_detector(use_yolo: bool = True) -> YOLODetector | MockDetector:
    """
    Factory para crear el detector apropiado.
    
    Args:
        use_yolo: Si True, usa YOLO real. Si False, usa MockDetector.
    """
    if use_yolo:
        try:
            return YOLODetector()
        except Exception as e:
            logger.warning(f"No se pudo cargar YOLO, usando MockDetector: {e}")
            return MockDetector()
    else:
        return MockDetector()