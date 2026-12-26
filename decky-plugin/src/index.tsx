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

type UpdateStatus = {
  current_version?: string;
  latest_version?: string;
  update_available?: boolean;
  release_url?: string;
  error?: string;
};

const startBridge = callable<[], BridgeStatus>("start_bridge");
const stopBridge = callable<[], BridgeStatus>("stop_bridge");
const getStatus = callable<[], BridgeStatus>("status");
const checkUpdate = callable<[], UpdateStatus>("check_update");

function Content() {
  const [status, setStatus] = useState<BridgeStatus>({ running: false });
  const [update, setUpdate] = useState<UpdateStatus>();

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
      <PanelSectionRow>
        <ButtonItem layout="below" onClick={async () => setUpdate(await checkUpdate())}>
          {update?.update_available
            ? `Update available: ${update.latest_version}`
            : "Check for updates"}
        </ButtonItem>
      </PanelSectionRow>
      {update?.release_url && <PanelSectionRow><div>{update.release_url}</div></PanelSectionRow>}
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
