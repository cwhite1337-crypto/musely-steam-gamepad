import {
  ButtonItem,
  PanelSection,
  PanelSectionRow,
} from "@decky/ui";
import { callable, definePlugin } from "@decky/api";
import { useEffect, useState } from "react";
import { FaGamepad, FaLink, FaSyncAlt } from "react-icons/fa";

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
  const [busy, setBusy] = useState(false);

  const refresh = async () => {
    setBusy(true);
    try {
      setStatus(await getStatus());
    } finally {
      setBusy(false);
    }
  };

  const runAction = async (action: () => Promise<BridgeStatus>) => {
    setBusy(true);
    try {
      setStatus(await action());
    } finally {
      setBusy(false);
    }
  };

  useEffect(() => {
    void refresh();
  }, []);

  return (
    <PanelSection title="Musely Gamepad">
      <PanelSectionRow>
        <div style={styles.hero}>
          <div style={styles.brandRow}>
            <div style={styles.logo}><FaGamepad /></div>
            <div>
              <div style={styles.title}>Second screen for Steam</div>
              <div style={styles.subtitle}>Controller, gyro, and companion tools</div>
            </div>
          </div>
          <div style={styles.statusRow}>
            <span style={{ ...styles.dot, background: status.running ? "#66c0f4" : "#8b929a" }} />
            <span>{status.running ? "Ready for a companion device" : "Bridge is offline"}</span>
          </div>
        </div>
      </PanelSectionRow>
      <PanelSectionRow>
        <ButtonItem layout="below" onClick={() => void runAction(startBridge)} disabled={busy || status.running}>
          {status.running ? "Bridge running with Steam" : "Start Musely bridge"}
        </ButtonItem>
      </PanelSectionRow>
      <PanelSectionRow>
        <ButtonItem layout="below" onClick={() => void runAction(stopBridge)} disabled={busy || !status.running}>
          Stop bridge
        </ButtonItem>
      </PanelSectionRow>
      <PanelSectionRow>
        <div style={styles.pairCard}>
          <div style={styles.cardHeader}><FaLink /> Pair your phone</div>
          <div style={styles.pairCode}>{status.starting ? "••••••" : status.pairing_code ?? "------"}</div>
          <div style={styles.cardHint}>
            Enter this code in the Musely app on your phone.
          </div>
          <ButtonItem layout="below" onClick={() => void refresh()} disabled={busy}>
            {busy ? "Refreshing..." : "Refresh pairing code"}
          </ButtonItem>
        </div>
      </PanelSectionRow>
      <PanelSectionRow>
        <ButtonItem layout="below" onClick={async () => setUpdate(await checkUpdate())}>
          <FaSyncAlt style={{ marginRight: 8 }} />
          {update?.update_available ? `Update available: ${update.latest_version}` : "Check for updates"}
        </ButtonItem>
      </PanelSectionRow>
      {update?.release_url && (
        <PanelSectionRow>
          <div style={styles.link}>{update.release_url}</div>
        </PanelSectionRow>
      )}
      {status.error && (
        <PanelSectionRow>
          <div style={styles.error}>{status.error}</div>
        </PanelSectionRow>
      )}
    </PanelSection>
  );
}

const styles: Record<string, React.CSSProperties> = {
  hero: {
    background: "linear-gradient(135deg, rgba(27, 59, 86, 0.92), rgba(18, 24, 32, 0.98))",
    borderRadius: 3,
    padding: "16px 16px 14px",
    boxShadow: "0 4px 18px rgba(0, 0, 0, 0.22)",
  },
  brandRow: { display: "flex", alignItems: "center", gap: 12 },
  logo: {
    width: 38,
    height: 38,
    display: "grid",
    placeItems: "center",
    borderRadius: "50%",
    background: "#66c0f4",
    color: "#17202a",
    fontSize: 19,
  },
  title: { fontSize: 16, fontWeight: 600, color: "#f5f5f5" },
  subtitle: { marginTop: 3, fontSize: 12, color: "#b8c4ce" },
  statusRow: {
    display: "flex",
    alignItems: "center",
    gap: 7,
    marginTop: 14,
    fontSize: 12,
    color: "#d6d7d8",
  },
  dot: { width: 8, height: 8, borderRadius: "50%", boxShadow: "0 0 8px rgba(102, 192, 244, 0.5)" },
  pairCard: {
    width: "100%",
    padding: "12px 14px 10px",
    borderRadius: 3,
    background: "rgba(27, 40, 53, 0.8)",
    boxSizing: "border-box",
  },
  cardHeader: { display: "flex", alignItems: "center", gap: 8, color: "#66c0f4", fontSize: 13, fontWeight: 600 },
  pairCode: { marginTop: 8, color: "#fff", fontSize: 28, fontWeight: 700, letterSpacing: 5 },
  cardHint: { margin: "5px 0 8px", color: "#9da8b2", fontSize: 11, lineHeight: 1.35 },
  link: { color: "#66c0f4", fontSize: 11, wordBreak: "break-all" },
  error: { color: "#e66b6b", fontSize: 12 },
};

export default definePlugin(() => ({
  name: "Musely Gamepad",
  titleView: <>Musely Gamepad</>,
  content: <Content />,
  icon: <FaGamepad />,
}));
