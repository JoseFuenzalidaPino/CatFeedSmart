#include <WiFi.h>
#include <PubSubClient.h>

// CONFIGURACION WIFI
const char* ssid = "Wokwi-GUEST";
const char* password = "";

// CONFIGURACION MQTT
const char* mqtt_server = "broker.hivemq.com";
const int mqtt_port = 1883;

const char* topic_estado = "catfeed/demo2026/estado";
const char* topic_control = "catfeed/demo2026/control";

// PINES DE LOS LED
const int ledVerde = 25;
const int ledRojo = 26;

// CONFIGURACION DEL PARPADEO
bool bloqueoSeguridad = false;
bool estadoLedRojo = false;

unsigned long ultimoParpadeo = 0;
const unsigned long intervaloParpadeo = 500;

// CONTROL DE COMUNICACION
unsigned long ultimoMensaje = 0;
const unsigned long tiempoSinDatos = 10000;
bool datosRecibidos = false;

WiFiClient espClient;
PubSubClient client(espClient);

// APAGAR AMBOS LED
void apagarLED() {
  digitalWrite(ledVerde, LOW);
  digitalWrite(ledRojo, LOW);
}

// RECIBIR MENSAJES MQTT
void callback(char* topic, byte* payload,
              unsigned int length) {

  String mensaje = "";

  for (unsigned int i = 0; i < length; i++) {
    mensaje += (char)payload[i];
  }

  mensaje.trim();

  Serial.print("Estado recibido: ");
  Serial.println(mensaje);

  ultimoMensaje = millis();
  datosRecibidos = true;

  // BLOQUEO DE SEGURIDAD
  if (mensaje == "BLOQUEO SEGURIDAD") {

    if (!bloqueoSeguridad) {

      Serial.println("------------------------------");
      Serial.println("ALERTA: Posible deposito vacio");
      Serial.println("Servomotor bloqueado");
      Serial.println("Revisar y rellenar el deposito");
      Serial.println("Enviar REINICIAR y luego ACTIVAR");
      Serial.println("------------------------------");

      estadoLedRojo = true;
      digitalWrite(ledRojo, HIGH);
      ultimoParpadeo = millis();
    }

    bloqueoSeguridad = true;
    digitalWrite(ledVerde, LOW);
  }

  // SISTEMA REINICIADO
  else if (mensaje == "SISTEMA REINICIADO") {

    bloqueoSeguridad = false;
    estadoLedRojo = false;

    apagarLED();

    Serial.println("Bloqueo eliminado");
    Serial.println("Enviar ACTIVAR para continuar");
  }

  // MANTENER ALERTA SI EXISTE BLOQUEO
  else if (bloqueoSeguridad) {
    return;
  }

  // COMIDA SUFICIENTE
  else if (mensaje == "COMIDA SUFICIENTE") {

    digitalWrite(ledVerde, HIGH);
    digitalWrite(ledRojo, LOW);
  }

  // POCA COMIDA
  else if (mensaje == "POCA COMIDA") {

    digitalWrite(ledVerde, LOW);
    digitalWrite(ledRojo, HIGH);
  }

  // SISTEMA DETENIDO O ERROR
  else if (mensaje == "SISTEMA DETENIDO" ||
           mensaje == "ERROR SENSOR" ||
           mensaje == "SISTEMA ACTIVADO") {

    apagarLED();
  }
}

// CONEXION MQTT
void conectarMQTT() {

  while (!client.connected()) {

    apagarLED();
    datosRecibidos = false;
    bloqueoSeguridad = false;

    Serial.println("Conectando a MQTT...");

    String clientId = "CatFeedMonitor-";
    clientId += String(random(0xffff), HEX);

    if (client.connect(clientId.c_str())) {

      Serial.println("MQTT conectado");

      client.subscribe(topic_estado);

      Serial.println("Comandos disponibles:");
      Serial.println("ACTIVAR");
      Serial.println("DETENER");
      Serial.println("REINICIAR");
    }
    else {

      Serial.println("Error MQTT");
      delay(5000);
    }
  }
}

// PARPADEO DEL LED ROJO
void controlarParpadeo() {

  if (bloqueoSeguridad && datosRecibidos) {

    if (millis() - ultimoParpadeo >=
        intervaloParpadeo) {

      ultimoParpadeo = millis();

      estadoLedRojo = !estadoLedRojo;

      digitalWrite(ledRojo, estadoLedRojo);
    }
  }
}

// CONFIGURACION INICIAL
void setup() {

  Serial.begin(115200);

  pinMode(ledVerde, OUTPUT);
  pinMode(ledRojo, OUTPUT);

  apagarLED();

  Serial.println("CATFEED SMART - MONITOR");

  WiFi.begin(ssid, password, 6);

  while (WiFi.status() != WL_CONNECTED) {

    delay(500);
    Serial.print(".");
  }

  Serial.println();
  Serial.println("WiFi conectado");

  client.setServer(mqtt_server, mqtt_port);
  client.setCallback(callback);
}

// FUNCIONAMIENTO PRINCIPAL
void loop() {

  if (!client.connected()) {
    conectarMQTT();
  }

  client.loop();

  // COMPROBAR PERDIDA DE COMUNICACION
  if (datosRecibidos &&
      millis() - ultimoMensaje > tiempoSinDatos) {

    apagarLED();

    datosRecibidos = false;
    bloqueoSeguridad = false;

    Serial.println("ALERTA: Sin datos del alimentador");
  }

  // CONTROLAR PARPADEO
  controlarParpadeo();

  // ENVIAR COMANDOS
  if (Serial.available()) {

    String comando = Serial.readStringUntil('\n');

    comando.trim();
    comando.toUpperCase();

    if (comando == "ACTIVAR" ||
        comando == "DETENER" ||
        comando == "REINICIAR") {

      bool enviado = client.publish(
        topic_control,
        comando.c_str()
      );

      if (enviado) {

        Serial.print("Orden enviada: ");
        Serial.println(comando);
      }
      else {

        Serial.println("Error al enviar orden");
      }
    }
    else {

      Serial.println("Comando no reconocido");
    }
  }

  delay(10);
}