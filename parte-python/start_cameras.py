# start_cameras.py
"""
Script para iniciar múltiples workers de cámaras.
Configurable para usar cámaras reales, webcams o simulación.
"""

import signal
import sys
import threading
import time
from typing import List

from common import config
from common.config import CameraConfig
from common.logging_utils import configure_logging
from detection.camera_worker import CameraWorker, SimulatedCameraWorker

logger = configure_logging(__name__)

# Evento global para detener todos los workers
stop_event = threading.Event()

def signal_handler(sig, frame):
    """Maneja Ctrl+C para detener limpiamente."""
    logger.info("\n⚠️  Señal de interrupción recibida, deteniendo workers...")
    stop_event.set()

def start_real_cameras(cameras: List[CameraConfig], use_yolo: bool = True) -> List[CameraWorker]:
    """
    Inicia workers para cámaras reales.
    
    Args:
        cameras: Lista de configuraciones de cámaras
        use_yolo: Si True, usa YOLO. Si False, usa MockDetector.
    
    Returns:
        Lista de workers iniciados
    """
    workers = []
    
    for camera in cameras:
        worker = CameraWorker(
            camera=camera,
            detection_server_host=config.DETECTION_SERVER_HOST,
            detection_server_port=config.DETECTION_SERVER_PORT,
            use_yolo=use_yolo,
            save_images=True,
            stop_event=stop_event
        )
        worker.start()
        workers.append(worker)
        logger.info(f"✓ Worker iniciado para cámara: {camera.name}")
    
    return workers

def start_simulated_cameras(num_cameras: int = 3, interval: float = 5.0) -> List[SimulatedCameraWorker]:
    """
    Inicia workers simulados.
    
    Args:
        num_cameras: Número de cámaras simuladas
        interval: Intervalo en segundos entre detecciones
    
    Returns:
        Lista de workers simulados
    """
    workers = []
    
    for i in range(num_cameras):
        camera_name = f"cam{i+1}"
        worker = SimulatedCameraWorker(
            camera_name=camera_name,
            detection_server_host=config.DETECTION_SERVER_HOST,
            detection_server_port=config.DETECTION_SERVER_PORT,
            interval_seconds=interval,
            stop_event=stop_event
        )
        worker.start()
        workers.append(worker)
        logger.info(f"✓ Simulador iniciado para: {camera_name}")
    
    return workers

def main():
    """Función principal."""
    # Registrar handler para Ctrl+C
    signal.signal(signal.SIGINT, signal_handler)
    
    logger.info("═══════════════════════════════════════════════════════")
    logger.info("  Sistema Distribuido IA - Launcher de Cámaras")
    logger.info("═══════════════════════════════════════════════════════")
    
    # CONFIGURACIÓN: Elige el modo de operación
    
    # Opción 1: Cámaras reales desde config
    use_real_cameras = False
    
    # Opción 2: Webcam local
    use_webcam = False
    
    # Opción 3: Simulación (para pruebas sin cámaras)
    use_simulation = True
    
    # Usar YOLO real o detector mock
    use_yolo_detection = False  # Cambiar a True si tienes el modelo YOLO
    
    workers = []
    
    try:
        if use_real_cameras:
            # Usar cámaras configuradas en config.py
            if not config.DEFAULT_CAMERAS:
                logger.error("❌ No hay cámaras configuradas en config.DEFAULT_CAMERAS")
                sys.exit(1)
            
            cameras = [
                CameraConfig(name=f"cam{i+1}", rtsp_url=url)
                for i, url in enumerate(config.DEFAULT_CAMERAS)
            ]
            
            logger.info(f"📹 Iniciando {len(cameras)} cámaras reales...")
            workers = start_real_cameras(cameras, use_yolo=use_yolo_detection)
        
        elif use_webcam:
            # Usar webcam local
            logger.info("📹 Iniciando webcam local...")
            cameras = [CameraConfig(name="webcam1", rtsp_url="webcam")]
            workers = start_real_cameras(cameras, use_yolo=use_yolo_detection)
        
        elif use_simulation:
            # Modo simulación
            num_cams = 3
            interval = 5.0
            logger.info(f"🎭 Iniciando {num_cams} cámaras simuladas (intervalo={interval}s)...")
            workers = start_simulated_cameras(num_cameras=num_cams, interval=interval)
        
        else:
            logger.error("❌ No se seleccionó ningún modo de operación")
            sys.exit(1)
        
        logger.info(f"\n✓ {len(workers)} workers activos")
        logger.info("📡 Enviando detecciones al DetectionServer...")
        logger.info("⏹️  Presiona Ctrl+C para detener\n")
        logger.info("═══════════════════════════════════════════════════════\n")
        
        # Esperar a que se detenga
        while not stop_event.is_set():
            time.sleep(1)
        
        # Esperar a que los workers terminen
        logger.info("⏳ Esperando a que los workers terminen...")
        for worker in workers:
            worker.join(timeout=5.0)
        
        logger.info("✓ Todos los workers detenidos")
    
    except Exception as e:
        logger.error(f"❌ Error fatal: {e}")
        import traceback
        traceback.print_exc()
        sys.exit(1)

if __name__ == "__main__":
    main()