import SwiftUI

struct ContentView: View {
    @StateObject private var input = InputController()
    @State private var host = ""
    @State private var pairCode = ""

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    header
                    pairingCard
                    connectionCard
                    motionCard
                }
                .padding(20)
            }
            .background(Color.steamBackground.ignoresSafeArea())
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text("MUSELY  /  GAMEPAD")
                        .font(.system(size: 14, weight: .semibold, design: .rounded))
                        .tracking(1.2)
                        .foregroundStyle(.white)
                }
            }
        }
        .onAppear {
            input.startMotionUpdates()
        }
        .onDisappear {
            input.stopMotionUpdates()
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Second screen for Steam")
                .font(.system(size: 25, weight: .bold, design: .rounded))
                .foregroundStyle(.white)
            Text("Keep maps, menus, and motion controls beside your game.")
                .font(.system(size: 14))
                .foregroundStyle(Color.steamMuted)
        }
    }

    private var pairingCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            sectionLabel("PAIR YOUR PHONE")
            TextField("Bridge IP address", text: $host)
                .keyboardType(.decimalPad)
                .textFieldStyle(SteamTextFieldStyle())
            TextField("Six-digit pairing code", text: $pairCode)
                .keyboardType(.numberPad)
                .textFieldStyle(SteamTextFieldStyle())
            Button {
                input.pair(host: host, code: pairCode)
            } label: {
                Label("Pair with bridge", systemImage: "link")
            }
            .buttonStyle(SteamPrimaryButtonStyle())
        }
        .cardStyle()
    }

    private var connectionCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            sectionLabel("CONNECTION")
            HStack {
                Circle()
                    .fill(input.isConnected ? Color.steamBlue : Color.gray)
                    .frame(width: 9, height: 9)
                Text(input.status)
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(.white)
                Spacer()
            }
            Button {
                input.toggleConnection(host: host)
            } label: {
                Label(input.isConnected ? "Disconnect" : "Connect to Steam", systemImage: input.isConnected ? "xmark" : "play.fill")
            }
            .buttonStyle(SteamSecondaryButtonStyle())
            .disabled(host.isEmpty && !input.isConnected)
        }
        .cardStyle()
    }

    private var motionCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            sectionLabel("MOTION SENSOR")
            motionValue("Gyro X", input.gyro.x)
            motionValue("Gyro Y", input.gyro.y)
            motionValue("Gyro Z", input.gyro.z)
        }
        .cardStyle()
    }

    private func sectionLabel(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 11, weight: .semibold))
            .tracking(1.4)
            .foregroundStyle(Color.steamBlue)
    }

    private func motionValue(_ label: String, _ value: Double) -> some View {
        HStack {
            Text(label).foregroundStyle(Color.steamMuted)
            Spacer()
            Text(value.formatted(.number.precision(.fractionLength(3))))
                .font(.system(.body, design: .monospaced))
                .foregroundStyle(.white)
        }
    }
}

private struct SteamTextFieldStyle: TextFieldStyle {
    func _body(configuration: TextField<Self._Label>) -> some View {
        configuration
            .padding(.horizontal, 12)
            .frame(height: 46)
            .background(Color.steamSurface)
            .clipShape(RoundedRectangle(cornerRadius: 5))
            .foregroundStyle(.white)
    }
}

private struct SteamPrimaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .frame(maxWidth: .infinity)
            .padding(.vertical, 12)
            .foregroundStyle(Color.steamInk)
            .background(Color.steamBlue.opacity(configuration.isPressed ? 0.75 : 1))
            .clipShape(RoundedRectangle(cornerRadius: 5))
    }
}

private struct SteamSecondaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .frame(maxWidth: .infinity)
            .padding(.vertical, 12)
            .foregroundStyle(.white)
            .background(Color.steamButton.opacity(configuration.isPressed ? 0.75 : 1))
            .clipShape(RoundedRectangle(cornerRadius: 5))
    }
}

private extension View {
    func cardStyle() -> some View {
        self
            .padding(16)
            .background(Color.steamCard)
            .clipShape(RoundedRectangle(cornerRadius: 7))
    }
}

private extension Color {
    static let steamBackground = Color(red: 0.09, green: 0.115, blue: 0.145)
    static let steamCard = Color(red: 0.12, green: 0.155, blue: 0.19)
    static let steamSurface = Color(red: 0.105, green: 0.135, blue: 0.165)
    static let steamButton = Color(red: 0.22, green: 0.28, blue: 0.34)
    static let steamBlue = Color(red: 0.4, green: 0.753, blue: 0.957)
    static let steamMuted = Color(red: 0.62, green: 0.68, blue: 0.73)
    static let steamInk = Color(red: 0.07, green: 0.12, blue: 0.16)
}
