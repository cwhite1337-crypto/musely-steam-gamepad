import CoreMotion
import Foundation
import GameController
import Network

final class InputController: ObservableObject {
    struct Vector {
        var x = 0.0
        var y = 0.0
        var z = 0.0
    }

    @Published private(set) var status = "Not connected"
    @Published private(set) var isConnected = false
    @Published private(set) var gyro = Vector()

    private let motionManager = CMMotionManager()
    private var bridgeHost = ""
    private var controller: GCController?
    private var connection: NWConnection?
    private var token = UserDefaults.standard.string(forKey: "bridge_token") ?? ""

    func pair(host: String, code: String) {
        guard let url = URL(string: "http://\(host):38129/api/pair") else {
            status = "Invalid bridge address"
            return
        }
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try? JSONSerialization.data(withJSONObject: [
            "device": "ios",
            "code": code
        ])
        status = "Pairing..."
        URLSession.shared.dataTask(with: request) { [weak self] data, _, error in
            guard let self else { return }
            DispatchQueue.main.async {
                if let error {
                    self.status = "Pairing failed: \(error.localizedDescription)"
                    return
                }
                guard let data,
                      let response = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                      let token = response["token"] as? String
                else {
                    self.status = "Pairing failed"
                    return
                }
                self.token = token
                UserDefaults.standard.set(token, forKey: "bridge_token")
                self.status = "Paired with bridge"
            }
        }.resume()
    }

    func toggleConnection(host: String) {
        if isConnected {
            isConnected = false
            connection?.cancel()
            connection = nil
            status = "Not connected"
            return
        }

        guard !token.isEmpty else {
            status = "Pair with the bridge first"
            return
        }
        bridgeHost = host
        connection = NWConnection(
            host: NWEndpoint.Host(host),
            port: NWEndpoint.Port(rawValue: 38127)!,
            using: .udp
        )
        connection?.stateUpdateHandler = { [weak self] state in
            DispatchQueue.main.async {
                if case .failed = state {
                    self?.status = "Bridge connection failed"
                    self?.isConnected = false
                }
            }
        }
        connection?.start(queue: .global(qos: .userInitiated))
        isConnected = true
        status = "Connected to \(host):38127"
        send(["type": "hello", "device": "iphone", "app_version": "0.1.0"])
        connectController()
    }

    func startMotionUpdates() {
        guard motionManager.isDeviceMotionAvailable else {
            status = "Phone motion sensors unavailable"
            return
        }

        motionManager.deviceMotionUpdateInterval = 1.0 / 60.0
        motionManager.startDeviceMotionUpdates(to: .main) { [weak self] motion, _ in
            guard let self, let motion else { return }
            self.gyro = Vector(
                x: motion.rotationRate.x,
                y: motion.rotationRate.y,
                z: motion.rotationRate.z
            )
            guard self.isConnected else { return }
            self.send([
                "type": "motion",
                "gyro": [
                    "x": motion.rotationRate.x,
                    "y": motion.rotationRate.y,
                    "z": motion.rotationRate.z
                ],
                "accel": [
                    "x": motion.userAcceleration.x,
                    "y": motion.userAcceleration.y,
                    "z": motion.userAcceleration.z
                ],
                "timestamp": Date().timeIntervalSince1970
            ])
        }
    }

    func stopMotionUpdates() {
        motionManager.stopDeviceMotionUpdates()
    }

    func sendButton(_ control: String, pressed: Bool) {
        send([
            "type": "button",
            "control": control,
            "value": pressed ? 1.0 : 0.0,
            "timestamp": Date().timeIntervalSince1970
        ])
    }

    private func connectController() {
        controller = GCController.controllers().first
        guard let gamepad = controller?.extendedGamepad else {
            status = "Connected; no supported controller found"
            return
        }

        gamepad.buttonA.pressedChangedHandler = { [weak self] _, _, pressed in
            self?.sendButton("a", pressed: pressed)
        }
    }

    private func send(_ packet: [String: Any]) {
        guard isConnected, !bridgeHost.isEmpty,
              JSONSerialization.isValidJSONObject(packet)
        else { return }
        var authenticatedPacket = packet
        authenticatedPacket["token"] = token
        guard let data = try? JSONSerialization.data(withJSONObject: authenticatedPacket)
        else { return }

        connection?.send(content: data, completion: .contentProcessed { [weak self] error in
            if error != nil {
                DispatchQueue.main.async {
                    self?.status = "Unable to send to bridge"
                }
            }
        })
    }
}
