# Demo Kubernetes - Microservicios con Spring Boot WebFlux

Dos microservicios reactivos con arquitectura hexagonal (puertos y adaptadores) desplegados en Kubernetes (Docker Desktop) con Supabase como base de datos.

## Arquitectura General

```
                         localhost:8080 (exterior)
                              │
┌─────────────────────────────┼────────────────────────────────────┐
│           Kubernetes Cluster (namespace: isael-fatama)            │
│                             │                                     │
│  ┌──────────────────────┐   │   ┌─────────────────────────────┐  │
│  │ ms-productos         │   │   │ ms-pedidos                  │  │
│  │ (ClusterIP)          │◄──────│ (LoadBalancer)               │  │
│  │ Solo acceso interno  │  DNS  │ Expuesto al exterior :8080   │  │
│  │ Puerto: 8081         │       │ Puerto: 8082                 │  │
│  └──────────┬───────────┘       └──────────────┬──────────────┘  │
│             └───────────┬──────────────────────┘                 │
└─────────────────────────┼────────────────────────────────────────┘
                          │
                 ┌────────▼────────┐
                 │    Supabase     │
                 │   PostgreSQL    │
                 │ (Shared Pooler) │
                 └─────────────────┘
```

**Flujo de red:**
- El usuario accede desde `localhost:8080` → llega a **ms-pedidos** (LoadBalancer)
- **ms-pedidos** llama internamente a **ms-productos** via DNS: `isael-fatama-ms-productos.isael-fatama.svc.cluster.local`
- **ms-productos** NO es accesible desde fuera del cluster (ClusterIP)
- Para probar ms-productos directamente, se usa `kubectl port-forward`

## Arquitectura Hexagonal (Puertos y Adaptadores)

```
pe.edu.vallegrande.[servicio]/
├── domain/                              ← Capa de dominio
│   └── model/                           ← Entidades puras
├── application/                         ← Capa de aplicación
│   ├── port/
│   │   ├── in/                          ← Puertos de entrada (casos de uso)
│   │   └── out/                         ← Puertos de salida (persistencia, clientes)
│   └── service/                         ← Implementación de casos de uso
├── infrastructure/                      ← Capa de infraestructura
│   └── adapter/
│       ├── in/rest/                     ← Adaptador de entrada (REST Controller)
│       └── out/
│           ├── persistence/             ← Adaptador de salida (R2DBC Repository)
│           └── client/                  ← Adaptador de salida (WebClient) [solo ms-pedidos]
└── Application.java
```

### Flujo de dependencias (siempre hacia adentro)

```
Controller ──usa──▶ IServicePort (interfaz)
Service ──implementa──▶ IServicePort | ──usa──▶ IRepositoryPort (interfaz)
RepositoryAdapter ──implementa──▶ IRepositoryPort
ClientAdapter ──implementa──▶ IClientPort
```

## Temas de Kubernetes cubiertos

| Tema | Archivo K8s |
|------|------------|
| Namespace | `00-namespace.yaml` |
| ConfigMap | `01-configmap.yaml` |
| Secret | `02-secret.yaml` |
| Deployment + Probes | `03-ms-productos-deployment.yaml`, `05-ms-pedidos-deployment.yaml` |
| Service ClusterIP (productos) | `04-ms-productos-service-clusterip.yaml` |
| Service LoadBalancer (pedidos) | `06-ms-pedidos-service-lb.yaml` |
| HPA (Autoscaling) | `07-hpa-productos.yaml`, `08-hpa-pedidos.yaml` |

---

## Requisitos

- Java 17+
- Maven 3.9+
- Docker Desktop (con Kubernetes habilitado)
- kubectl

---

## Paso 1: Configurar Supabase

1. Ir a **SQL Editor** en Supabase y ejecutar el contenido de `init.sql`

---

## Paso 2: Construir las imágenes Docker

```bash
cd demo_kubectl

docker build -t isaelfatamadev/ms-productos:1.0.0 ./ms-productos
docker build -t isaelfatamadev/ms-pedidos:1.0.0 ./ms-pedidos
```

---

## Paso 3: Crear el namespace

```bash
kubectl apply -f k8s/00-namespace.yaml
```

Verificar:
```bash
kubectl get namespaces | grep isael-fatama
```

---

## Paso 4: Crear ConfigMap y Secret

```bash
kubectl apply -f k8s/01-configmap.yaml
kubectl apply -f k8s/02-secret.yaml
```

Verificar:
```bash
# Ver el ConfigMap
kubectl get configmap -n isael-fatama

# Ver los datos del ConfigMap
kubectl describe configmap isael-fatama-db-config -n isael-fatama

# Ver el Secret (los valores aparecen en base64)
kubectl get secret -n isael-fatama

# Ver los datos del Secret decodificados
kubectl get secret isael-fatama-db-secret -n isael-fatama -o jsonpath='{.data.DB_USER}' | base64 -d
```

---

## Paso 5: Desplegar ms-productos (ClusterIP - solo interno)

```bash
kubectl apply -f k8s/03-ms-productos-deployment.yaml
kubectl apply -f k8s/04-ms-productos-service-clusterip.yaml
```

Verificar:
```bash
# Ver los pods de ms-productos
kubectl get pods -n isael-fatama -l app=isael-fatama-ms-productos

# Esperar a que estén Ready (2/2 pods)
kubectl get pods -n isael-fatama -l app=isael-fatama-ms-productos -w

# Ver el servicio ClusterIP
kubectl get svc isael-fatama-ms-productos -n isael-fatama

# Ver logs de un pod (reemplazar <pod-name> con el nombre real)
kubectl logs -f <pod-name> -n isael-fatama

# Si un pod tiene error, diagnosticar
kubectl describe pod <pod-name> -n isael-fatama
```

---

## Paso 6: Desplegar ms-pedidos (LoadBalancer - expuesto en localhost:8080)

```bash
kubectl apply -f k8s/05-ms-pedidos-deployment.yaml
kubectl apply -f k8s/06-ms-pedidos-service-lb.yaml
```

Verificar:
```bash
# Ver los pods de ms-pedidos
kubectl get pods -n isael-fatama -l app=isael-fatama-ms-pedidos

# Esperar a que estén Ready
kubectl get pods -n isael-fatama -l app=isael-fatama-ms-pedidos -w

# Ver el servicio LoadBalancer (EXTERNAL-IP debe ser localhost)
kubectl get svc isael-fatama-ms-pedidos -n isael-fatama

# Ver TODOS los recursos desplegados hasta ahora
kubectl get all -n isael-fatama
```

---

## Paso 7: Configurar auto-escalamiento (HPA)

```bash
kubectl apply -f k8s/07-hpa-productos.yaml
kubectl apply -f k8s/08-hpa-pedidos.yaml
```

Verificar:
```bash
# Ver el estado de los HPAs
kubectl get hpa -n isael-fatama

# Ver en tiempo real cómo escala
kubectl get hpa -n isael-fatama -w
```

---

## Paso 8: Probar ms-pedidos (LoadBalancer - acceso directo)

ms-pedidos está expuesto en `localhost:8080`, se accede directo sin port-forward:

```bash
# Listar pedidos
curl http://localhost:8080/api/pedidos

# Crear pedido (internamente llama a ms-productos via ClusterIP)
curl -X POST http://localhost:8080/api/pedidos \
  -H "Content-Type: application/json" \
  -d '{"productId":2,"quantity":3}'

# Obtener pedido por ID
curl http://localhost:8080/api/pedidos/1

# Cancelar pedido
curl -X PATCH http://localhost:8080/api/pedidos/1/cancel

# Health check
curl http://localhost:8080/actuator/health
```

---

## Paso 9: Probar ms-productos (ClusterIP - requiere port-forward)

ms-productos NO está expuesto al exterior. Para probarlo directamente, abrir port-forward en otra terminal:

```bash
# Terminal 2: abrir el túnel
kubectl port-forward svc/isael-fatama-ms-productos 8081:80 -n isael-fatama
```

```bash
# Terminal 1: probar los endpoints

# Listar productos
curl http://localhost:8081/api/productos

# Crear producto
curl -X POST http://localhost:8081/api/productos \
  -H "Content-Type: application/json" \
  -d '{"name":"SSD 1TB","price":120.00,"stock":40}'

# Obtener producto por ID
curl http://localhost:8081/api/productos/1

# Actualizar producto
curl -X PUT http://localhost:8081/api/productos/1 \
  -H "Content-Type: application/json" \
  -d '{"name":"Laptop HP Updated","price":2600.00,"stock":45}'

# Eliminar producto (soft delete)
curl -X DELETE http://localhost:8081/api/productos/1

# Descontar stock
curl -X PATCH "http://localhost:8081/api/productos/1/decrease-stock?quantity=5"

# Health check
curl http://localhost:8081/actuator/health
```

---

## Paso 10: Verificar la comunicación interna

Para confirmar que ms-pedidos llama a ms-productos internamente:

```bash
# 1. Listar productos (via port-forward, verificar que hay stock)
curl http://localhost:8081/api/productos

# 2. Crear un pedido desde ms-pedidos (via LoadBalancer)
#    Esto hace que ms-pedidos llame a ms-productos internamente para:
#    - Verificar que el producto existe
#    - Verificar que hay stock suficiente
#    - Descontar el stock
curl -X POST http://localhost:8080/api/pedidos \
  -H "Content-Type: application/json" \
  -d '{"productId":1,"quantity":2}'

# 3. Verificar que el stock se descontó en ms-productos
curl http://localhost:8081/api/productos/1

# 4. Intentar pedir más de lo que hay en stock (debe dar error)
curl -X POST http://localhost:8080/api/pedidos \
  -H "Content-Type: application/json" \
  -d '{"productId":1,"quantity":99999}'
```

### Postman
Importar el archivo `Demo_Kubectl.postman_collection.json` en Postman. Las variables `productos_url` y `pedidos_url` están configuradas en la raíz de la colección.

---

## Comunicación entre microservicios

`ms-pedidos` se comunica con `ms-productos` usando el DNS interno de Kubernetes:

```
http://isael-fatama-ms-productos.isael-fatama.svc.cluster.local
```

Configurado via `PRODUCTOS_SERVICE_URL` en el deployment de ms-pedidos. El adaptador de salida `ProductoClientAdapter` usa `WebClient` reactivo para consumir el API.

---

## Tipos de Service: ClusterIP vs NodePort vs LoadBalancer

| Aspecto | ClusterIP | NodePort | LoadBalancer |
|---------|-----------|----------|--------------|
| Acceso | Solo dentro del cluster | Desde fuera, por IP del nodo | Desde fuera, por IP pública/localhost |
| IP | IP interna virtual | IP del nodo + puerto (30000-32767) | IP externa (o localhost en Docker Desktop) |
| Uso típico | Comunicación interna entre microservicios | Exponer sin cloud provider | Exponer en cloud o Docker Desktop |
| Seguridad | Más seguro (no expuesto) | Puerto abierto en el nodo | Controlado por cloud/Docker |
| Puerto | Cualquiera | Rango fijo 30000-32767 | Cualquiera |

**¿Qué usamos en este proyecto?**
- **ms-productos → ClusterIP**: Solo ms-pedidos lo necesita, no el usuario. Se accede internamente via DNS.
- **ms-pedidos → LoadBalancer**: Es la puerta de entrada. El usuario accede desde `localhost:8080`. En Docker Desktop, LoadBalancer asigna `localhost` automáticamente.
- Para probar ms-productos de forma aislada: `kubectl port-forward`.

---

## Comandos útiles de diagnóstico

```bash
# Ver eventos del namespace
kubectl get events -n isael-fatama --sort-by='.lastTimestamp'

# Ver el consumo de recursos
kubectl top pods -n isael-fatama

# Entrar a un pod
kubectl exec -it <pod-name> -n isael-fatama -- sh

# Reiniciar un deployment
kubectl rollout restart deployment/isael-fatama-ms-productos -n isael-fatama

# Ver historial de rollout
kubectl rollout history deployment/isael-fatama-ms-productos -n isael-fatama

# Escalar manualmente
kubectl scale deployment/isael-fatama-ms-productos --replicas=3 -n isael-fatama
```

---

## Limpieza

```bash
kubectl delete namespace isael-fatama
```

---

## Glosario: Cada archivo y cada término explicado

### Archivos de Kubernetes (carpeta `k8s/`)

#### `00-namespace.yaml`
| Término | Significado |
|---------|-------------|
| `apiVersion: v1` | Versión del API de Kubernetes que se usa. `v1` es la versión estable para recursos básicos como Namespace, Service, ConfigMap, Secret. |
| `kind: Namespace` | Tipo de recurso. Un **Namespace** es un espacio de nombres que agrupa y aísla recursos dentro del cluster. Es como una carpeta lógica. |
| `metadata` | Bloque de metadatos del recurso: nombre, labels, anotaciones. |
| `name: isael-fatama` | Nombre único del namespace dentro del cluster. Todos los demás recursos se crean dentro de este namespace. |
| `labels` | Etiquetas clave-valor para organizar y filtrar recursos. No afectan el comportamiento, pero permiten buscar recursos con `kubectl get -l app=isael-fatama`. |

#### `01-configmap.yaml`
| Término | Significado |
|---------|-------------|
| `kind: ConfigMap` | Recurso que almacena datos de configuración **no sensibles** como pares clave-valor. Se inyectan como variables de entorno en los pods. |
| `namespace: isael-fatama` | Indica en qué namespace vive este recurso. |
| `data` | Bloque donde se definen los pares clave-valor. Cada clave se convierte en una variable de entorno. |
| `DB_HOST` | Host del servidor de base de datos (Supabase Shared Pooler). |
| `DB_PORT` | Puerto de conexión. `6543` es el puerto del pooler de Supabase (no el `5432` directo). |
| `DB_NAME` | Nombre de la base de datos (`postgres` por defecto en Supabase). |
| `DB_SSL_MODE` | Modo de SSL para la conexión. `require` fuerza conexión encriptada. |
| `SERVER_PORT_PRODUCTOS` | Puerto en el que arranca ms-productos dentro del contenedor. |
| `SERVER_PORT_PEDIDOS` | Puerto en el que arranca ms-pedidos dentro del contenedor. |

#### `02-secret.yaml`
| Término | Significado |
|---------|-------------|
| `kind: Secret` | Recurso que almacena datos **sensibles** (contraseñas, tokens, claves). Kubernetes los guarda codificados en base64 internamente. |
| `type: Opaque` | Tipo genérico de Secret (el más común). Otros tipos: `kubernetes.io/tls` para certificados, `kubernetes.io/dockerconfigjson` para credenciales de registro Docker. |
| `stringData` | Forma de definir los valores en **texto plano**. Kubernetes los convierte a base64 automáticamente. La alternativa es `data:` donde tú pones los valores ya en base64 manualmente. |
| `DB_USER` | Usuario de la base de datos. En Supabase Shared Pooler incluye el project ref: `postgres.cuircpzhagegsdgjguxw`. |
| `DB_PASSWORD` | Contraseña de la base de datos. |

#### `03-ms-productos-deployment.yaml` y `05-ms-pedidos-deployment.yaml`
| Término | Significado |
|---------|-------------|
| `kind: Deployment` | Recurso que gestiona la creación y actualización de pods. Define cuántas réplicas correr, qué imagen usar, y cómo actualizar. |
| `replicas: 2` | Cantidad de pods (instancias) que Kubernetes debe mantener corriendo. Si uno muere, crea otro automáticamente. |
| `selector.matchLabels` | Define cómo el Deployment encuentra sus pods. Debe coincidir con los labels del `template.metadata.labels`. |
| `template` | Plantilla que define cómo crear cada pod. |
| `spec.containers` | Lista de contenedores dentro del pod. Normalmente un pod tiene un solo contenedor. |
| `image` | Imagen Docker a usar. `isaelfatamadev/ms-productos:1.0.0` = usuario Docker Hub / nombre imagen : versión. |
| `imagePullPolicy: IfNotPresent` | No descargar la imagen si ya existe localmente. Necesario en Docker Desktop para usar imágenes construidas localmente. Otras opciones: `Always` (siempre descargar), `Never` (nunca descargar). |
| `containerPort` | Puerto que el contenedor expone. Es informativo, no restringe tráfico. |
| `envFrom` | Inyecta **todas** las claves de un ConfigMap o Secret como variables de entorno al contenedor. |
| `configMapRef` | Referencia a un ConfigMap específico. |
| `secretRef` | Referencia a un Secret específico. |
| `env` | Variables de entorno definidas individualmente (no todas de golpe como `envFrom`). |
| `valueFrom.configMapKeyRef` | Toma el valor de una clave específica de un ConfigMap. |
| `resources.requests` | Mínimo de CPU/RAM que el pod necesita. Kubernetes lo usa para decidir en qué nodo colocar el pod. |
| `resources.limits` | Máximo de CPU/RAM que el pod puede usar. Si lo supera, Kubernetes lo mata (OOMKilled). |
| `cpu: "100m"` | 100 milicores = 0.1 CPU. 1000m = 1 CPU completo. |
| `memory: "256Mi"` | 256 mebibytes de RAM. MiB (mebibytes) ≈ MB (megabytes). |
| `startupProbe` | Verifica que la aplicación **arrancó correctamente**. Mientras no pase, readiness y liveness no se ejecutan. Útil para apps lentas como Spring Boot. |
| `readinessProbe` | Verifica que el pod **puede recibir tráfico**. Si falla, Kubernetes deja de enviarle requests (lo saca del Service) pero NO lo mata. |
| `livenessProbe` | Verifica que el pod **sigue vivo**. Si falla, Kubernetes **reinicia** el pod. |
| `httpGet` | Tipo de probe que hace un GET HTTP a la ruta indicada. Respuesta 200-399 = éxito. |
| `initialDelaySeconds` | Segundos a esperar antes de ejecutar la primera probe. |
| `periodSeconds` | Intervalo en segundos entre cada chequeo. |
| `failureThreshold` | Cantidad de fallos consecutivos antes de declarar el pod como no saludable. |
| `/actuator/health` | Endpoint de Spring Boot Actuator que reporta el estado de la aplicación. |
| `/actuator/health/readiness` | Endpoint específico para readiness. Spring Boot separa liveness y readiness cuando `probes.enabled: true`. |
| `/actuator/health/liveness` | Endpoint específico para liveness. |
| `PRODUCTOS_SERVICE_URL` | Variable que ms-pedidos usa para saber dónde está ms-productos. Usa el DNS interno de K8s. |
| `svc.cluster.local` | Sufijo DNS estándar de Kubernetes. Formato: `<service-name>.<namespace>.svc.cluster.local`. No es el nombre de tu cluster, es un estándar que todos los clusters usan. |

#### `04-ms-productos-service-clusterip.yaml`
| Término | Significado |
|---------|-------------|
| `kind: Service` | Recurso que expone un grupo de pods bajo un nombre DNS estable y una IP virtual. Los pods pueden morir y recrearse, pero el Service mantiene la misma dirección. |
| `type: ClusterIP` | Tipo de Service que solo es accesible **dentro** del cluster. Asigna una IP virtual interna. Es el tipo por defecto. ms-productos usa este tipo porque solo ms-pedidos lo consume internamente. |
| `selector` | Filtra qué pods pertenecen a este Service. Busca pods cuyo label coincida con `app: isael-fatama-ms-productos`. |
| `port: 80` | Puerto en el que el Service escucha dentro del cluster. Otros pods llaman a `isael-fatama-ms-productos:80`. |
| `targetPort: 8081` | Puerto real al que se reenvía el tráfico dentro del pod (donde corre la app Java). El Service traduce: `puerto 80 del service → puerto 8081 del contenedor`. |
| `protocol: TCP` | Protocolo de red. TCP es el estándar para HTTP. |

#### `06-ms-pedidos-service-lb.yaml`
| Término | Significado |
|---------|-------------|
| `type: LoadBalancer` | Tipo de Service que solicita un balanceador de carga externo. En Docker Desktop asigna `localhost`. En la nube (GKE, EKS, AKS) crea una IP pública. Este es el único servicio expuesto al exterior. |
| `port: 8080` | Puerto externo en el que el LoadBalancer escucha. El usuario accede desde `localhost:8080`. |
| `targetPort: 8082` | Puerto del contenedor donde corre ms-pedidos. El LoadBalancer traduce: `puerto 8080 externo → puerto 8082 del contenedor`. |

#### `07-hpa-productos.yaml` y `08-hpa-pedidos.yaml`
| Término | Significado |
|---------|-------------|
| `apiVersion: autoscaling/v2` | Versión v2 del API de autoscaling. Soporta métricas por recurso (CPU, RAM) y métricas custom. |
| `kind: HorizontalPodAutoscaler` | Recurso que escala automáticamente la cantidad de pods de un Deployment según métricas. **Horizontal** = más pods (no más recursos por pod). |
| `scaleTargetRef` | Referencia al Deployment que debe escalar. |
| `minReplicas: 2` | Mínimo de pods que siempre deben estar corriendo. |
| `maxReplicas: 5` | Máximo de pods que puede crear. |
| `metrics` | Lista de métricas que el HPA observa para decidir si escalar. |
| `type: Resource` | Tipo de métrica basada en recursos del contenedor (CPU o memoria). |
| `resource.name: cpu` | Métrica a observar: uso de CPU. |
| `averageUtilization: 70` | Si el promedio de CPU de todos los pods supera el 70%, el HPA crea más pods. Si baja, reduce pods. |

---

### Archivos de Spring Boot

#### `pom.xml`
| Término | Significado |
|---------|-------------|
| `groupId: pe.edu.vallegrande` | Identificador de la organización. Convención inversa del dominio. |
| `artifactId` | Nombre único del proyecto/artefacto. |
| `spring-boot-starter-webflux` | Starter para crear APIs reactivas (no bloqueantes). Usa Netty en lugar de Tomcat. |
| `spring-boot-starter-data-r2dbc` | Starter para acceso reactivo a bases de datos (R2DBC). Alternativa reactiva a JDBC/JPA. |
| `spring-boot-starter-actuator` | Starter que agrega endpoints de monitoreo (`/actuator/health`, `/actuator/metrics`). Los probes de K8s usan estos endpoints. |
| `r2dbc-postgresql` | Driver R2DBC para PostgreSQL. Permite conexiones reactivas (no bloqueantes) a la BD. |
| `lombok` | Librería que genera automáticamente getters, setters, constructores con anotaciones (`@Data`, `@RequiredArgsConstructor`). |

#### `application.yml`
| Término | Significado |
|---------|-------------|
| `server.port: ${SERVER_PORT:8081}` | Puerto del servidor. `${}` lee una variable de entorno. `:8081` es el valor por defecto si la variable no existe. |
| `spring.r2dbc.url` | URL de conexión R2DBC. Formato: `r2dbc:postgresql://host:port/database?sslMode=require`. |
| `sslMode=require` | Fuerza conexión SSL. Supabase lo requiere para conexiones externas. |
| `management.endpoints.web.exposure.include` | Lista de endpoints de Actuator que se exponen via HTTP. |
| `management.endpoint.health.probes.enabled` | Habilita los endpoints separados `/readiness` y `/liveness` para que K8s los use. |
| `servicios.productos-url` | Propiedad custom que define la URL base de ms-productos. El `ProductoClientAdapter` la lee con `@Value`. |

#### `Dockerfile`
| Término | Significado |
|---------|-------------|
| `FROM maven:3.9-eclipse-temurin-17-alpine AS build` | **Etapa 1 (build)**: Imagen base con Maven y Java 17 para compilar. `alpine` es una distro Linux mínima. |
| `WORKDIR /app` | Directorio de trabajo dentro del contenedor. |
| `COPY pom.xml .` | Copia el pom.xml primero (para cachear dependencias en Docker). |
| `RUN mvn dependency:go-offline -B` | Descarga todas las dependencias. `-B` = modo batch (sin colores ni prompts). Se ejecuta antes de copiar el código para aprovechar la caché de Docker. |
| `COPY src ./src` | Copia el código fuente. |
| `RUN mvn package -DskipTests -B` | Compila y empaqueta el JAR. `-DskipTests` omite tests para acelerar el build. |
| `FROM eclipse-temurin:17-jre-alpine` | **Etapa 2 (runtime)**: Imagen mínima solo con JRE (sin JDK ni Maven). Imagen final más pequeña y segura. |
| `COPY --from=build` | Copia el JAR compilado de la etapa 1 a la etapa 2. Esto es **multi-stage build**. |
| `EXPOSE 8081` | Documenta qué puerto usa el contenedor. Es informativo, no abre puertos realmente. |
| `ENTRYPOINT` | Comando que se ejecuta cuando el contenedor arranca. |

---

### Archivos de Arquitectura Hexagonal (Java)

#### Capa `domain/model/`
| Archivo | Significado |
|---------|-------------|
| `Producto.java` | Entidad de dominio. Representa un producto con sus atributos: `id`, `name`, `price`, `stock`, `active`. |
| `Pedido.java` | Entidad de dominio. Representa un pedido: `id`, `productId`, `quantity`, `total`, `status`, `date`. |
| `Producto.java` (en ms-pedidos) | DTO (Data Transfer Object). Copia ligera de Producto que ms-pedidos usa para deserializar la respuesta de ms-productos via WebClient. No es entidad de BD. |

| Anotación | Significado |
|-----------|-------------|
| `@Data` | Lombok: genera getters, setters, `toString()`, `equals()`, `hashCode()`. |
| `@NoArgsConstructor` | Lombok: genera constructor sin argumentos. Necesario para que frameworks como R2DBC creen instancias. |
| `@AllArgsConstructor` | Lombok: genera constructor con todos los campos. |
| `@Table("productos")` | Indica el nombre de la tabla en la BD que mapea esta clase. |
| `@Id` | Marca el campo como clave primaria. |

#### Capa `application/port/in/`
| Archivo | Significado |
|---------|-------------|
| `IProductoServicePort.java` | **Puerto de entrada**. Interfaz que define los casos de uso: `findAll()`, `findById()`, `create()`, `update()`, `delete()`, `decreaseStock()`. El Controller depende de esta interfaz, no de la implementación. |
| `IPedidoServicePort.java` | Puerto de entrada para pedidos: `findAll()`, `findById()`, `create()`, `cancel()`. |

#### Capa `application/port/out/`
| Archivo | Significado |
|---------|-------------|
| `IProductoRepositoryPort.java` | **Puerto de salida**. Interfaz que define las operaciones de persistencia: `findAllActive()`, `findById()`, `save()`, `decreaseStock()`. El Service usa esta interfaz, no el repository de Spring directamente. |
| `IPedidoRepositoryPort.java` | Puerto de salida para persistencia de pedidos: `findAll()`, `findById()`, `save()`. |
| `IProductoClientPort.java` | Puerto de salida para comunicación externa. Define cómo ms-pedidos obtiene datos de ms-productos: `findById()`, `decreaseStock()`. |

#### Capa `application/service/`
| Archivo | Significado |
|---------|-------------|
| `ProductoService.java` | **Caso de uso**. Implementa `IProductoServicePort` (puerto de entrada) y usa `IProductoRepositoryPort` (puerto de salida). Contiene la lógica de negocio. |
| `PedidoService.java` | Caso de uso de pedidos. Implementa `IPedidoServicePort`, usa `IPedidoRepositoryPort` y `IProductoClientPort`. |

| Anotación/Término | Significado |
|--------------------|-------------|
| `@Service` | Marca la clase como un bean de Spring de tipo servicio. Spring la detecta y la inyecta donde se necesite. |
| `@RequiredArgsConstructor` | Lombok: genera un constructor con todos los campos `final`. Spring usa este constructor para inyectar las dependencias automáticamente. |
| `Mono<T>` | Tipo reactivo que emite 0 o 1 elemento. Equivalente reactivo a `Optional<T>` o una respuesta individual. |
| `Flux<T>` | Tipo reactivo que emite 0 a N elementos. Equivalente reactivo a `List<T>` o un stream de datos. |
| `.flatMap()` | Operador reactivo que transforma un elemento en otro `Mono`/`Flux`. Se usa cuando la transformación es asíncrona (otra llamada a BD o HTTP). |
| `.switchIfEmpty()` | Operador que se ejecuta si el `Mono`/`Flux` anterior no emitió ningún elemento. Lo usamos para lanzar errores 404. |
| `Mono.error()` | Crea un `Mono` que emite un error. Es el `throw` del mundo reactivo. |
| `ResponseStatusException` | Excepción de Spring WebFlux que se convierte automáticamente en una respuesta HTTP con el código y mensaje indicado. |

#### Capa `infrastructure/adapter/in/rest/`
| Archivo | Significado |
|---------|-------------|
| `ProductoController.java` | **Adaptador de entrada REST**. Recibe peticiones HTTP y las delega al puerto de entrada (`IProductoServicePort`). |
| `PedidoController.java` | Adaptador de entrada REST para pedidos. |

| Anotación | Significado |
|-----------|-------------|
| `@RestController` | Combina `@Controller` + `@ResponseBody`. Cada método retorna datos directamente como JSON (no una vista HTML). |
| `@RequestMapping("/api/productos")` | Ruta base para todos los endpoints de este controller. |
| `@GetMapping` | Mapea peticiones HTTP GET. |
| `@PostMapping` | Mapea peticiones HTTP POST (crear recurso). |
| `@PutMapping` | Mapea peticiones HTTP PUT (actualizar recurso completo). |
| `@PatchMapping` | Mapea peticiones HTTP PATCH (actualizar recurso parcialmente). |
| `@DeleteMapping` | Mapea peticiones HTTP DELETE (eliminar recurso). |
| `@PathVariable` | Extrae un valor de la URL. Ej: `/api/productos/{id}` → `@PathVariable Long id`. |
| `@RequestParam` | Extrae un valor de los query params. Ej: `?quantity=5` → `@RequestParam Integer quantity`. |
| `@RequestBody` | Deserializa el cuerpo JSON de la petición en un objeto Java. |
| `@ResponseStatus(HttpStatus.CREATED)` | Cambia el código HTTP de respuesta de 200 a 201 (Created). |
| `@ResponseStatus(HttpStatus.NO_CONTENT)` | Responde con 204 (No Content) sin cuerpo. |

#### Capa `infrastructure/adapter/out/persistence/`
| Archivo | Significado |
|---------|-------------|
| `ProductoRepository.java` | Interfaz de Spring Data R2DBC. Extiende `ReactiveCrudRepository` que provee métodos CRUD reactivos automáticos (`findById`, `save`, `deleteById`, `findAll`). |
| `ProductoRepositoryAdapter.java` | **Adaptador de salida**. Implementa `IProductoRepositoryPort` y delega las operaciones al `ProductoRepository` de Spring. Es el puente entre la capa de aplicación y la infraestructura. |
| `PedidoRepository.java` | Interfaz R2DBC para pedidos. |
| `PedidoRepositoryAdapter.java` | Adaptador de salida para pedidos. |

| Término | Significado |
|---------|-------------|
| `ReactiveCrudRepository<Producto, Long>` | Interfaz de Spring que genera implementaciones CRUD reactivas automáticamente. `Producto` = tipo de entidad, `Long` = tipo del ID. |
| `findByActiveTrue()` | Método derivado de Spring Data. Spring genera la query `SELECT * FROM productos WHERE active = true` automáticamente por el nombre del método. |
| `@Query("UPDATE ... RETURNING *")` | Query SQL personalizada. `RETURNING *` es de PostgreSQL: ejecuta el UPDATE y devuelve la fila actualizada. |
| `@Component` | Marca la clase como un bean de Spring. Similar a `@Service` pero más genérico. |

#### Capa `infrastructure/adapter/out/client/`
| Archivo | Significado |
|---------|-------------|
| `ProductoClientAdapter.java` | **Adaptador de salida HTTP**. Implementa `IProductoClientPort`. Usa `WebClient` (cliente HTTP reactivo) para llamar al API de ms-productos. |

| Término | Significado |
|---------|-------------|
| `WebClient` | Cliente HTTP reactivo y no bloqueante de Spring WebFlux. Reemplaza a `RestTemplate` (que es bloqueante). |
| `WebClient.builder().baseUrl()` | Configura la URL base para todas las llamadas. En K8s es el DNS del servicio de productos. |
| `.uri("/api/productos/{id}", id)` | Define la ruta del endpoint con variables de path. |
| `.retrieve()` | Ejecuta la petición HTTP y prepara la respuesta para ser procesada. |
| `.bodyToMono(Producto.class)` | Deserializa el cuerpo JSON de la respuesta en un objeto `Producto` envuelto en un `Mono`. |
| `@Value("${servicios.productos-url}")` | Inyecta el valor de la propiedad `servicios.productos-url` del `application.yml`. En K8s se sobreescribe con la variable de entorno `PRODUCTOS_SERVICE_URL`. |

---

### Archivo `init.sql`
| Término | Significado |
|---------|-------------|
| `BIGSERIAL` | Tipo de PostgreSQL: entero de 8 bytes con autoincremento. Genera IDs automáticamente. |
| `PRIMARY KEY` | Restricción que hace al campo único y no nulo. Identifica cada fila. |
| `VARCHAR(100)` | Texto de longitud variable, máximo 100 caracteres. |
| `DECIMAL(10,2)` | Número decimal con 10 dígitos totales y 2 decimales. Ideal para precios. |
| `DEFAULT` | Valor que se asigna automáticamente si no se especifica al insertar. |
| `TIMESTAMP` | Tipo de dato para fecha y hora. |
| `NOW()` | Función de PostgreSQL que retorna la fecha y hora actual. |
