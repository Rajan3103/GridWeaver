# GridWeaver

GridWeaver is a real-time monitoring and balancing system for a city microgrid: a local power network of solar panels, home batteries and smart meters. It collects live readings from every device, works out which parts of the city need power, and shows it all on a map.

The devices are simulated, so the project runs without any physical hardware.

> **Status:** early development. See [Features](#features) for what is done and what is planned.

## The problem

Electricity grids were designed for a few large power stations sending power one way, to homes. Rooftop solar panels and home batteries change that:

- **Solar power is unpredictable.** Output drops when clouds pass and stops at night, often just as people need more power.
- **Power now flows both ways.** A home can draw power from the grid one minute and supply it the next.
- **Supply and demand must match at all times.** If one zone uses more than it can get, its equipment can overload and the power can fail, even while a nearby zone has power to spare.
- **There are many small devices.** A person cannot watch hundreds of panels and batteries and react in time.
- **Storms make it worse.** Many devices can fail or send unusual readings at the same moment.

## Our solution

GridWeaver will:

1. **Collect** readings from every device as they happen.
2. **Track** what each device is doing, such as generating, charging or faulty.
3. **Balance** supply and demand by using batteries and moving power between zones.
4. **Show** the live state of the city on one dashboard.
5. **Test** itself under pressure with a simulated storm.

## How it works

```mermaid
flowchart LR
    A[Device simulator] --> B[Kafka]
    B --> C[Spring Boot backend]
    C <--> D[(MySQL)]
    C -->|WebSocket| E[React dashboard]
```

1. The **simulator** acts as the solar panels, batteries and smart meters, and sends their readings.
2. **Kafka** carries the readings, so a sudden burst of messages does not overwhelm the backend.
3. The **backend** processes the readings, updates each device's state and balances the zones.
4. The **dashboard** receives live updates and shows them on the map.

This is the planned design. The parts are being built separately and are not connected yet.

## Features

✅ Done  |  🚧 In progress  |  📋 Planned

### Dashboard

| Feature | What it does | Status |
| --- | --- | --- |
| Page layout and theme | Header, map area and side panel in the Handloom theme | ✅ |
| Sample city data | 4 zones and 240 nodes to build with until the backend is connected | ✅ |
| City map | Shows the zones on a 3D globe with street, satellite and terrain views | ✅ |
| Live markers | Shows each device, coloured by its state | 🚧 |
| Node details and search | Shows one device's details, found by clicking or by ID | ✅ |
| State filter | Highlights devices in one state, with a count for each | ✅ |
| Zone strips | Shows each zone as woven cloth, with its load and a click to focus on it | ✅ |
| Statistics panels | Shows totals such as grid load and devices in each state | 📋 |
| Event log | Lists recent changes and faults | 📋 |
| Power flow lines | Shows power moving across the map | 📋 |
| Heatmaps | Shows where activity is highest | 📋 |

### Backend

| Feature | What it does | Status |
| --- | --- | --- |
| Data models | Devices, zones, connections, power transfers, commands and events | 🚧 |
| Device registration | Adds new solar panels, batteries and smart meters to the database | 🚧 |
| Data ingestion | Takes in many readings at once using Java virtual threads | 📋 |
| State machine | Controls how a device moves between states | 📋 |
| Zone balancing | Matches supply and demand across zones | 📋 |
| WebSocket output | Sends live updates to the dashboard | 📋 |
| Event log API | Provides the history of grid events | 📋 |

### Kafka and device simulator

| Feature | What it does | Status |
| --- | --- | --- |
| Kafka setup | Topic, retry and error settings | ✅ |
| Event format | One shared message format for device readings, with validation | ✅ |
| Kafka producer | Sends device readings to Kafka | 🚧 |
| Kafka consumer | Receives readings, rejects invalid ones and passes the rest on | 🚧 |
| Backend handoff | Passes checked readings from Kafka to the backend | 🚧 |
| Device simulator | Creates virtual devices that send readings continuously | 📋 |
| Storm scenario | Simulates a storm and the recovery after it | 📋 |

### DevOps and testing

| Feature | What it does | Status |
| --- | --- | --- |
| Docker containers | Runs the whole system, including Kafka, the same way on any computer | 📋 |
| CI | Builds and tests every change automatically | 📋 |
| Load tests | Checks how the system copes with a large number of messages | 📋 |
| Memory benchmark | Measures how much memory the system uses | 📋 |

## Technology

| Part | Built with |
| --- | --- |
| Dashboard | React, Vite, JavaScript, MapLibre GL, plain CSS |
| Backend | Java 21, Spring Boot, MySQL, WebSocket |
| Messaging | Apache Kafka |
| Testing | Vitest for the dashboard, JUnit for Java |

## Run it

Only the dashboard can be run so far. You need Node.js 22.12 or newer.

```bash
git clone https://github.com/Rajan3103/GridWeaver.git
cd GridWeaver/frontend
npm install
npm run dev
```

Open the address shown in the terminal, usually http://localhost:5173.

The backend needs database settings that have not been added yet. Its run steps will go here once it can start.

## Project folders

| Folder | What is in it |
| --- | --- |
| [`frontend`](frontend) | The dashboard. See its [README](frontend/README.md) for more detail. |
| [`backend`](backend) | The Spring Boot server |
| [`iot-simulator`](iot-simulator) | The device simulator and Kafka code. See [GRIDWEAVER_KAFKA_IOT.md](GRIDWEAVER_KAFKA_IOT.md) for its plan and progress. |

## Team

| Member | Responsibility |
| --- | --- |
| Karthig Rajan S | Team lead and frontend |
| Yashwanth | Backend |
| Rohan Naik | Kafka and device simulator |
| Koteeswari R | DevOps and testing |

## Contributing

1. Work on your own branch, not on `main`.
2. Keep your changes inside your own part of the project.
3. Open a pull request into `main` and ask for a review.
4. When you finish a feature, update its status in this README.
