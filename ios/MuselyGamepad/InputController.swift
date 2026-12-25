import CoreMotion
import Foundation
import GameController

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

    func toggleConnection(host: String) {
        if isConnected {
            isConnected = false
            status = "Not connected"
            return
        }

        bridgeHost = host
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
        guard isConnected, !bridgeHost.isEmpty else { return }
        // UDP transport is added in the next implementation step.
        _ = packet
    }
}
