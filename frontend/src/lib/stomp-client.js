export function connectStomp({ url, token, destinations = [], onMessage, onConnect, onError }) {
  let socket = null;
  let active = true;
  let reconnectTimer = null;
  let heartbeatTimer = null;
  let attempts = 0;

  function sendFrame(command, headers = {}, body = "") {
    if (!socket || socket.readyState !== WebSocket.OPEN) return;
    const lines = [command, ...Object.entries(headers).map(([key, value]) => `${key}:${value}`), "", body];
    socket.send(lines.join("\n") + "\0");
  }

  function parseFrames(data) {
    return String(data).split("\0").filter((frame) => frame.trim()).forEach((frame) => {
      const normalized = frame.replace(/^\r?\n/, "");
      const separator = normalized.search(/\r?\n\r?\n/);
      if (separator < 0) return;
      const headerBlock = normalized.slice(0, separator);
      const body = normalized.slice(separator).replace(/^\r?\n\r?\n/, "");
      const lines = headerBlock.split(/\r?\n/);
      const command = lines.shift();
      const headers = {};
      lines.forEach((line) => {
        const index = line.indexOf(":");
        if (index > 0) headers[line.slice(0, index)] = line.slice(index + 1);
      });
      if (command === "CONNECTED") {
        attempts = 0;
        destinations.forEach((destination, index) => sendFrame("SUBSCRIBE", {
          id: `sub-${index}`, destination, ack: "auto",
        }));
        onConnect?.((destination, body) => sendFrame("SEND", { destination, "content-type": "application/json" }, JSON.stringify(body)));
      } else if (command === "MESSAGE") {
        onMessage?.(headers.destination, body);
      } else if (command === "ERROR") {
        onError?.(body || headers.message || "STOMP broker error");
      }
    });
  }

  function scheduleReconnect() {
    if (!active || reconnectTimer) return;
    const delay = Math.min(1000 * 2 ** attempts, 15000);
    attempts += 1;
    reconnectTimer = window.setTimeout(() => {
      reconnectTimer = null;
      open();
    }, delay);
  }

  function open() {
    if (!active) return;
    try {
      socket = new WebSocket(url);
      socket.onopen = () => {
        sendFrame("CONNECT", {
          host: window.location.host,
          "accept-version": "1.2",
          "heart-beat": "10000,10000",
          Authorization: `Bearer ${token}`,
        });
      };
      socket.onmessage = (event) => parseFrames(event.data);
      socket.onerror = () => onError?.("WebSocket connection error");
      socket.onclose = () => {
        if (heartbeatTimer) window.clearInterval(heartbeatTimer);
        heartbeatTimer = null;
        scheduleReconnect();
      };
      heartbeatTimer = window.setInterval(() => {
        if (socket?.readyState === WebSocket.OPEN) socket.send("\n");
      }, 10000);
    } catch (error) {
      onError?.(error.message);
      scheduleReconnect();
    }
  }

  open();
  return () => {
    active = false;
    if (reconnectTimer) window.clearTimeout(reconnectTimer);
    if (heartbeatTimer) window.clearInterval(heartbeatTimer);
    if (socket?.readyState === WebSocket.OPEN) sendFrame("DISCONNECT", { receipt: "disconnect" });
    socket?.close();
  };
}
