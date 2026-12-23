# GridWeaver frontend

GridWeaver is a live dashboard for a city microgrid: a local power network of solar panels and home batteries. This folder holds the web page that shows the grid on a map.

**Status:** the project setup, theme, page layout, sample data, city map, node markers, node details, search, state filter and zone strips are done. Statistics panels are next.

## What we are building

The dashboard will let someone watching the grid see:

- where each solar panel and battery is
- what each one is doing now: generating, charging, discharging, idle or faulty
- how much power is moving, and in which direction
- what changed recently, such as a battery developing a fault

Data will travel through the system like this:

```text
Device simulator -> Kafka -> Spring Boot backend -> WebSocket -> This dashboard
```

The dashboard uses sample data until it is connected to the backend, which is planned for Week 2.

## Frontend features

### Done

- React and Vite project setup
- Handloom theme: colours, node state colours and fonts
- Page layout with a header, map area and side panel
- Small-screen layout, with the panel below the map
- Sample city data: 4 zones and 240 nodes
- City map with OpenStreetMap tiles and zone outlines
- Solar and battery markers, coloured by state, with faults marked by a cross
- Node details: click a marker or search by ID
- State list with counts, which highlights one state on the map
- Woven zone strips in the header: one thread per node, zone load, and zone focus

### Upcoming

- [ ] Statistics panels
- [ ] Event log
- [ ] Power flow lines
- [ ] Heatmaps
- [ ] Live updates from the backend over WebSocket

## Backend features

The backend is in the `backend` folder and uses Java 21 and Spring Boot.

### In the code now

- Spring Boot project setup
- First drafts of three data models:
  - **Solar node:** rated power, current output, temperature, total energy, status and location
  - **Battery node:** capacity, charge limits, stored energy, charging and discharging power, state and location
  - **Smart meter:** consumer type, load, consumption, voltage, frequency and location
- Libraries added for MySQL, Kafka, WebSocket, security and monitoring, but not used yet

There are no API or WebSocket endpoints yet.

### Planned

| Feature | What it does | Owner |
| --- | --- | --- |
| Data ingestion | Takes in many node messages at once using virtual threads | Yashwanth |
| State machine | Controls how a node moves between states | Yashwanth |
| Zone balancing | Balances power supply and demand in each zone | Yashwanth |
| WebSocket output | Sends live updates to this dashboard | Yashwanth |
| Event log API | Provides the history of grid events | Yashwanth |
| Device simulator | Creates virtual devices that send readings | Rohan |
| Storm scenario | Tests the grid under extreme conditions | Rohan |
| Kafka producer and consumer | Carries device messages to the backend | Rohan |
| Docker, CI and load tests | Runs and tests the whole system | Koteeswari |

## Node message format

The frontend expects each node update to look like this:

```json
{
  "nodeId": "BAT-00012",
  "type": "BATTERY",
  "zone": "A",
  "lat": 12.97,
  "lng": 77.59,
  "powerKw": 3.2,
  "chargePct": 76,
  "state": "DISCHARGING",
  "timestamp": "2026-12-19T12:00:00Z"
}
```

- `type` is `SOLAR` or `BATTERY`.
- `powerKw` is positive when the node feeds the grid and negative when it draws power.
- `chargePct` is `null` for solar nodes.

| State | Used by | Colour |
| --- | --- | --- |
| `GENERATING` | Solar | `#F0AE1B` |
| `CHARGING` | Battery | `#35A877` |
| `DISCHARGING` | Battery | `#E0437F` |
| `IDLE` | Battery | `#9DB3B5` |
| `FAULT` | Solar and battery | `#7A1F1F` |

### To agree before connecting the backend

- **Solar states:** the backend model uses `ACTIVE`, `INACTIVE` and `FAULT`, while the frontend expects `GENERATING` and `FAULT`.
- **Zone:** the backend models do not have a zone yet.
- **Smart meters:** the backend has a model for them, but this message format does not include them.

## Run it

You need Node.js 22.12 or newer.

```bash
cd frontend
npm install
npm run dev
```

Open the address shown in the terminal, usually http://localhost:5173.

| Command | What it does |
| --- | --- |
| `npm run dev` | Starts the app for development |
| `npm run build` | Builds the production version into `dist` |
| `npm run preview` | Serves the built version locally |
| `npm run lint` | Checks the code for common mistakes |
| `npm test` | Runs the Vitest tests |

## Built with

- React and Vite, in plain JavaScript
- Plain CSS
- Anybody and Hanken Grotesk fonts
- Vitest for tests
- Leaflet and OpenStreetMap for the map

## Folders

| Folder | What goes in it |
| --- | --- |
| `src/components` | React components |
| `src/data` | Sample data |
| `src/lib` | Helper functions and the map marker |
| `src/styles` | Theme, layout and map CSS |
