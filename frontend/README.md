# GridWeaver frontend

GridWeaver is a live dashboard for a city microgrid: a local power network of solar panels and home batteries. This folder holds the web page that shows the grid on a map.

**Status:** Week 1 is complete. The dashboard runs on sample data: 4 zones and 240 nodes around central Bengaluru. Week 2 connects it to the backend.

For the whole project, including the backend, simulator and team, see the [main README](../README.md).

## Setup

You need [Node.js](https://nodejs.org/) 22.12 or newer.

```bash
cd frontend
npm install
npm run dev
```

Open the address shown in the terminal, usually http://localhost:5173.

| Command | What it does |
| --- | --- |
| `npm run dev` | Starts the app for development, reloading on every change |
| `npm test` | Runs all tests once |
| `npm run build` | Builds the production version into `dist` |
| `npm run preview` | Serves the built version locally, after `npm run build` |
| `npm run lint` | Checks the code for common mistakes |

## What it does

- **Map:** a 3D globe that becomes a flat city map as you zoom in, with 4 zones outlined. Each node has a small icon: solar panels are diamonds, batteries are cells filled to their charge level, and faults get a white cross. Zoomed out, one dot marks the grid; clicking it flies back to the city.
- **Map views:** Street (OpenStreetMap), Satellite (Esri), Satellite + labels (Esri imagery with road and place names) and Terrain (OpenTopoMap). The buttons are at the top left of the map.
- **Node details:** click a marker, or search by ID such as `bat-00012`, to see its type, state, zone, power, charge, position and last reading.
- **State list:** a count of nodes in each state. Selecting a state dims all others on the map.
- **Zone strips:** each zone appears in the header as woven cloth, one thread per node in its state colour, with the zone's load. "High" marks zones above 80%. Selecting a zone moves the map to it and counts only its nodes.
- **Works everywhere:** phones from 390px wide, full keyboard use with visible focus, screen reader labels, and the device's reduced motion setting.

## Files

| File | Purpose |
| --- | --- |
| `index.html` | The single web page. React fills in the `root` element. |
| `src/main.jsx` | Starting point: loads the fonts and styles, then starts the app |
| `src/App.jsx` | The page layout. It remembers the selected node, state filter and focused zone, and shares them with the map, header and panel. |
| **Components** | |
| `src/components/GridMap.jsx` | The MapLibre map: the globe, the view buttons, zone outlines and labels, and one icon per node. Only nodes that change are sent to the map. |
| `src/components/SidePanel.jsx` | The panel beside the map: search, node details and the state list |
| `src/components/ZoneCloth.jsx` | The woven zone strips in the header, with load and zone focus |
| **Data and helpers** | |
| `src/data/mockGrid.js` | The sample city: 4 zones, and 240 nodes on a grid of plots so they never overlap. The same city appears on every load. |
| `src/lib/states.js` | Every state with its label and colour. This is the only JavaScript file with state colours. It also counts states, calculates load and describes power in words. |
| `src/lib/mapViews.js` | The four map views, their tile servers and credits, and the starting map style with the globe |
| `src/lib/markerIcons.js` | Draws the node icons: shape, charge fill, fault cross, and the larger ringed icon for the selected node. Each look is drawn once and shared. |
| `src/lib/nodeDetails.js` | Finds a node by ID and formats its details as text |
| `src/lib/weave.js` | Orders the threads and draws the woven cloth on a canvas |
| `src/lib/*.test.js`, `src/data/*.test.js` | Tests for the files above |
| **Styles** | |
| `src/styles/theme.css` | The Handloom colours and fonts, as CSS variables |
| `src/styles/layout.css` | The page layout, including the phone layout |
| `src/styles/map.css`, `panel.css`, `zoneCloth.css` | Styles for the map, side panel and zone strips |
| **Project files** | |
| `public/gridweaver-icon.svg` | The browser tab icon |
| `scripts/run-vitest.mjs` | Starts the tests. It prevents a Windows problem where the tests fail if the terminal spells the drive as `d:` instead of `D:`. |
| `vite.config.js` | Vite settings |
| `.oxlintrc.json` | Settings for `npm run lint` |
| `package.json`, `package-lock.json` | The project's libraries and commands, with exact versions |

## Node message format

The dashboard expects each node update to look like this:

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

| Field | Meaning |
| --- | --- |
| `nodeId` | A unique ID, such as `SOL-00001` or `BAT-00012` |
| `type` | `SOLAR` or `BATTERY` |
| `zone` | The zone the node is in: `A`, `B`, `C` or `D` |
| `lat`, `lng` | The node's position |
| `powerKw` | Positive when the node feeds the grid, negative when it draws power |
| `chargePct` | Battery charge from 0 to 100. `null` for solar. |
| `state` | See the table below |
| `timestamp` | When the reading was taken, in ISO 8601 format |

| State | Used by | Colour |
| --- | --- | --- |
| `GENERATING` | Solar | `#F0AE1B` |
| `CHARGING` | Battery | `#35A877` |
| `DISCHARGING` | Battery | `#E0437F` |
| `IDLE` | Battery | `#9DB3B5` |
| `FAULT` | Solar and battery | `#7A1F1F` |

### To agree before connecting the backend

- **ID name:** the backend and simulator call it `deviceId`, while the dashboard expects `nodeId`.
- **Solar states:** the backend uses `ACTIVE`, `INACTIVE` and `FAULT`, while the dashboard expects `GENERATING` and `FAULT`.
- **Smart meters:** the backend has them, but this format does not include them yet.

## Coming next

- Statistics panels
- Event log
- Power flow lines
- Heatmaps
- Live updates from the backend over WebSocket

## Built with

React and Vite in plain JavaScript, MapLibre GL with OpenStreetMap, Esri and OpenTopoMap tiles, plain CSS, the Anybody and Hanken Grotesk fonts, and Vitest for tests.
