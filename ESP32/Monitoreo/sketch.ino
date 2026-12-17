#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <time.h>
#include <PubSubClient.h>

// CONFIGURACION WIFI
const char* ssid = "Wokwi-GUEST";
const char* password = "";

// CONFIGURACION MQTT
const char* mqtt_server = "TU_BROKER_EMQX";
const int mqtt_port = 8883;

const char* mqtt_user = "TU_USUARIO_MQTT";
const char* mqtt_password = "TU_PASSWORD_MQTT";

// CERTIFICADO CA EMQX
const char* root_ca = R"PEM(
-----BEGIN CERTIFICATE-----
MIIDjjCCAnagAwIBAgIQAzrx5qcRqaC7KGSxHQn65TANBgkqhkiG9w0BAQsFADBh
MQswCQYDVQQGEwJVUzEVMBMGA1UEChMMRGlnaUNlcnQgSW5jMRkwFwYDVQQLExB3
d3cuZGlnaWNlcnQuY29tMSAwHgYDVQQDExdEaWdpQ2VydCBHbG9iYWwgUm9vdCBH
MjAeFw0xMzA4MDExMjAwMDBaFw0zODAxMTUxMjAwMDBaMGExCzAJBgNVBAYTAlVT
MRUwEwYDVQQKEwxEaWdpQ2VydCBJbmMxGTAXBgNVBAsTEHd3dy5kaWdpY2VydC5j
b20xIDAeBgNVBAMTF0RpZ2lDZXJ0IEdsb2JhbCBSb290IEcyMIIBIjANBgkqhkiG
9w0BAQEFAAOCAQ8AMIIBCgKCAQEAuzfNNNx7a8myaJCtSnX/RrohCgiN9RlUyfuI
2/Ou8jqJkTx65qsGGmvPrC3oXgkkRLpimn7Wo6h+4FR1IAWsULecYxpsMNzaHxmx
1x7e/dfgy5SDN67sH0NO3Xss0r0upS/kqbitOtSZpLYl6ZtrAGCSYP9PIUkY92eQ
q2EGnI/yuum06ZIya7XzV+hdG82MHauVBJVJ8zUtluNJbd134/tJS7SsVQepj5Wz
tCO7TG1F8PapspUwtP1MVYwnSlcUfIKdzXOS0xZKBgyMUNGPHgm+F6HmIcr9g+UQ
vIOlCsRnKPZzFBQ9RnbDhxSJITRNrw9FDKZJobq7nMWxM4MphQIDAQABo0IwQDAP
BgNVHRMBAf8EBTADAQH/MA4GA1UdDwEB/wQEAwIBhjAdBgNVHQ4EFgQUTiJUIBiV
5uNu5g/6+rkS7QYXjzkwDQYJKoZIhvcNAQELBQADggEBAGBnKJRvDkhj6zHd6mcY
1Yl9PMWLSn/pvtsrF9+wX3N3KjITOYFnQoQj8kVnNeyIv/iPsGEMNKSuIEyExtv4
NeF22d+mQrvHRAiGfzZ0JFrabA0UWTW98kndth/Jsw1HKj2ZL7tcu7XUIOGZX1NG
Fdtom/DzMNU+MeKNhJ7jitralj41E6Vf8PlwUHBHQRFXGU7Aj64GxJUTFy8bJZ91
8rGOmaFvE7FBcf6IKshPECBV1/MUReXgRPTqh5Uykw7+U0b6LJ3/iyK5S9kJRaTe
pLiaWN0bfVKfjllDiIGknibVb63dDcY3fe0Dkhvld1927jyNxF1WW6LZZm6zNTfl
MrY=
-----END CERTIFICATE-----
)PEM";

// TOPICOS MQTT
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

// CLIENTE MQTT SEGURO
WiFiClientSecure espClient;
PubSubClient client(espClient);

// APAGAR AMBOS LED
void apagarLED() {

  digitalWrite(ledVerde, LOW);
  digitalWrite(ledRojo, LOW);
}

// CONEXION WIFI
void conectarWiFi() {

  WiFi.begin(ssid, password, 6);

  while (WiFi.status() != WL_CONNECTED) {

    delay(500);
    Serial.print(".");
  }

  Serial.println();
  Serial.println("WiFi conectado");
}

// SINCRONIZAR FECHA Y HORA
void sincronizarHora() {

  Serial.println("Sincronizando fecha y hora...");

  configTime(
          0,
          0,
          "pool.ntp.org",
          "time.nist.gov"
  );

  time_t ahora = time(nullptr);

  while (ahora < 1700000000) {

    delay(500);
    Serial.print(".");

    ahora = time(nullptr);
  }

  Serial.println();
  Serial.println("Fecha y hora sincronizadas");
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

// CONEXION MQTT SEGURA
void conectarMQTT() {

  while (!client.connected()) {

    apagarLED();

    datosRecibidos = false;
    bloqueoSeguridad = false;
    estadoLedRojo = false;

    if (WiFi.status() != WL_CONNECTED) {

      Serial.println("Reconectando WiFi...");

      conectarWiFi();
    }

    Serial.println("Conectando a MQTT mediante TLS...");

    String clientId = "CatFeedMonitorTLS-";

    clientId += String(random(0xffff), HEX);

    if (client.connect(
            clientId.c_str(),
            mqtt_user,
            mqtt_password
    )) {

      Serial.println("MQTT conectado mediante TLS");

      bool suscrito = client.subscribe(topic_estado);

      if (suscrito) {

        Serial.println("Solicitud de suscripcion enviada");
        Serial.println(topic_estado);
      }
      else {

        Serial.println("Error al enviar suscripcion");

        client.disconnect();

        delay(5000);

        continue;
      }

      Serial.println("------------------------------");
      Serial.println("Comandos disponibles:");
      Serial.println("ACTIVAR");
      Serial.println("DETENER");
      Serial.println("REINICIAR");
      Serial.println("------------------------------");
    }
    else {

      Serial.print("Error MQTT. Codigo: ");
      Serial.println(client.state());

      Serial.println("Reintentando en 5 segundos...");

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

  Serial.println("------------------------------");
  Serial.println("CATFEED SMART - MONITOR TLS");
  Serial.println("Comunicacion MQTT segura");
  Serial.println("------------------------------");

  // CONECTAR WIFI
  conectarWiFi();

  // SINCRONIZAR HORA PARA VALIDAR TLS
  sincronizarHora();

  // CONFIGURAR CERTIFICADO CA
  espClient.setCACert(root_ca);

  Serial.println("Validacion TLS habilitada");

  // CONFIGURAR MQTT
  client.setServer(mqtt_server, mqtt_port);

  client.setCallback(callback);

  client.setKeepAlive(30);

  client.setSocketTimeout(15);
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
    estadoLedRojo = false;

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
