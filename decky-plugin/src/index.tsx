import {
  ButtonItem,
  PanelSection,
  PanelSectionRow,
} from "@decky/ui";
import { callable, definePlugin } from "@decky/api";
import { useEffect, useState } from "react";
import { FaGamepad } from "react-icons/fa";

type BridgeStatus = {
  running: boolean;
  starting?: boolean;
  error?: string;
  pairing_code?: string;
  udp_port?: number;
  http_port?: number;
};

const startBridge = callable<[], BridgeStatus>("start_bridge");
const stopBridge = callable<[], BridgeStatus>("stop_bridge");
const getStatus = callable<[], BridgeStatus>("status");

function Content() {
  const [status, setStatus] = useState<BridgeStatus>({ running: false });

  const refresh = async () => setStatus(await getStatus());

  useEffect(() => {
    void refresh();
  }, []);

  return (
    <PanelSection title="Musely Gamepad">
      <PanelSectionRow>
        <ButtonItem layout="below" onClick={async () => setStatus(await startBridge())}>
          {status.running ? "Bridge running with Steam" : "Start Musely bridge"}
        </ButtonItem>
      </PanelSectionRow>
      <PanelSectionRow>
        <ButtonItem layout="below" onClick={async () => setStatus(await stopBridge())}>
          Stop bridge
        </ButtonItem>
      </PanelSectionRow>
      <PanelSectionRow>
        <ButtonItem layout="below" onClick={() => void refresh()}>
          {status.starting ? "Starting..." : `Pairing code: ${status.pairing_code ?? "not running"}`}
        </ButtonItem>
      </PanelSectionRow>
      {status.error && (
        <PanelSectionRow>
          <div>{status.error}</div>
        </PanelSectionRow>
      )}
    </PanelSection>
  );
}

export default definePlugin(() => ({
  name: "Musely Gamepad",
  titleView: <>Musely Gamepad</>,
  content: <Content />,
  icon: <FaGamepad />,
}));
