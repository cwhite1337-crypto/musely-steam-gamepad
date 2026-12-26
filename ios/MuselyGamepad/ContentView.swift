import SwiftUI

struct ContentView: View {
    @StateObject private var input = InputController()
    @State private var host = ""
    @State private var pairCode = ""

    var body: some View {
        NavigationStack {
            Form {
                Section("Ubuntu bridge") {
                    TextField("Bridge IP address", text: $host)
                        .keyboardType(.decimalPad)

                    TextField("Six-digit pairing code", text: $pairCode)
                        .keyboardType(.numberPad)

                    Button("Pair with bridge") {
                        input.pair(host: host, code: pairCode)
                    }

                    Button(input.isConnected ? "Disconnect" : "Connect") {
                        input.toggleConnection(host: host)
                    }
                    .disabled(host.isEmpty && !input.isConnected)

                    Text(input.status)
                        .foregroundStyle(.secondary)
                }

                Section("Motion") {
                    LabeledContent("Gyro X", value: input.gyro.x.formatted(.number.precision(.fractionLength(3))))
                    LabeledContent("Gyro Y", value: input.gyro.y.formatted(.number.precision(.fractionLength(3))))
                    LabeledContent("Gyro Z", value: input.gyro.z.formatted(.number.precision(.fractionLength(3))))
                }

                Section("Controls") {
                    Button("Send A") {
                        input.sendButton("a", pressed: true)
                        input.sendButton("a", pressed: false)
                    }
                }
            }
            .navigationTitle("Musely Gamepad")
        }
        .onAppear {
            input.startMotionUpdates()
        }
        .onDisappear {
            input.stopMotionUpdates()
        }
    }
}
