# Robotic Factory

Course project in four stages: robot threads and locks, logging and remote persistence, JSON and a simulation
microservice, and event-driven simulation with Kafka. This is the final version (stage 4).

## Folders

- `fr.tp.inf112.projects.robotsim`: the simulator (Eclipse Java project).
- `fr.tp.slr201.projects.robotsim.service.simulation`: the simulation microservice (Spring Boot, Maven).

## Requirements

- Java 17 or later and Eclipse IDE for Java Developers (it includes Maven support).
- Apache Kafka 3.8.1 (`kafka_2.13-3.8.1`), which needs Zookeeper. On Windows I run it in WSL.
- The Kafka client jars (`kafka-clients` and `slf4j-api`) are already in `fr.tp.inf112.projects.robotsim/libs/kafka`.

## Kafka

Start Zookeeper and the broker from the Kafka folder, each one in its own terminal:

```
bin/zookeeper-server-start.sh config/zookeeper.properties
bin/kafka-server-start.sh config/server.properties
```

`config/server.properties` must contain `listeners=PLAINTEXT://localhost:9092`. If Kafka runs in WSL and the Java
programs run on Windows, use these two lines instead, otherwise Windows cannot reach the port:

```
listeners=PLAINTEXT://0.0.0.0:9092
advertised.listeners=PLAINTEXT://localhost:9092
```

If the broker does not start because of the `/tmp/kafka-logs` folder, delete that folder and start it again.

## Eclipse setup

1. File > Import > General > Existing Projects into Workspace, and choose `fr.tp.inf112.projects.robotsim`.
2. File > Import > Maven > Existing Maven Projects, and choose `fr.tp.slr201.projects.robotsim.service.simulation`.
   Wait until Maven finishes downloading the dependencies.
3. The service uses the model classes of the simulator. Right click on the service project > Build Path >
   Configure Build Path > Projects, select Classpath, click Add... and choose `fr.tp.inf112.projects.robotsim`.
   The simulator must not depend on the service.
4. Check that `libs/kafka/kafka-clients-3.8.1.jar` and `libs/kafka/slf4j-api-2.0.16.jar` are in the build path of the
   simulator (Libraries > Classpath). If not, add them with Add JARs. Do not mark them as exported in the Order and
   Export tab, the service gets its own Kafka and SLF4J versions from Maven.
5. Project > Clean on both projects. The Problems view should have no errors.

## Running the event-driven version

Start these in this order and leave them running:

1. Zookeeper and the Kafka broker.
2. `FactoryPersistenceServer` of the simulator (`config/FactoryPersistenceServer.launch`, port 8889).
3. `SimulationServiceApplication` of the microservice (Run As > Spring Boot App, port 8080). Wait for the log
   `Started SimulationServiceApplication`.
4. `SimulatorApplication` of the simulator (`config/SimulatorApplication-events.launch`, arguments
   `events localhost 8889 localhost 8080`).

In the simulator window: File > Save Canvas, with a name that ends in `.factory` (for example `test.factory`), then
Animation > Start Animation. The robots move on the screen. Animation > Stop Animation stops them.

The service sends the whole factory to the Kafka topic `simulation-<factory id>` every time it changes. To see the
events outside the simulator:

```
bin/kafka-topics.sh --list --bootstrap-server localhost:9092
bin/kafka-console-consumer.sh --topic simulation-test.factory --bootstrap-server localhost:9092
```

In the sample factory the robots stop at the conveyor after a few seconds, so the model does not change after that.

## Other modes

`SimulatorApplication` takes the mode as first argument, with a launch file for each one in `config`:

- `local` (default): everything runs in the simulator.
- `roundtrip`: the model goes through JSON before it is shown.
- `persistence`: the models are saved on the persistence server.
- `distributed`: the viewer asks the microservice for the model 10 times per second.
- `events`: the viewer reads the Kafka events of the microservice.

## Tests

Right click on the `test` folder of the simulator > Run As > JUnit Test. All 15 tests should pass.
