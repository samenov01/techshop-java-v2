import SwiftUI

enum Palette {
    static let paper = Color(red: 0xFA / 255, green: 0xFB / 255, blue: 0xF7 / 255)
    static let ink = Color(red: 0x20 / 255, green: 0x33 / 255, blue: 0x29 / 255)
    static let leaf = Color(red: 0x24 / 255, green: 0x49 / 255, blue: 0x36 / 255)
    static let muted = Color(red: 0x52 / 255, green: 0x66 / 255, blue: 0x5B / 255)
    static let sage = Color(red: 0xE8 / 255, green: 0xF0 / 255, blue: 0xE8 / 255)
}

enum LoadState: Equatable {
    case loading
    case ready
    case failed(String)
}

struct ShellView: View {
    @AppStorage("serverURL") private var serverURL = ServerAddress.defaultValue
    @State private var state: LoadState = .loading
    @State private var reloadToken = 0
    @State private var showSettings = false

    var body: some View {
        ZStack {
            Palette.paper.ignoresSafeArea()
            if let url = ServerAddress.url(from: serverURL) {
                WebView(url: url, reloadToken: reloadToken, state: $state, onSettings: { showSettings = true })
                    .ignoresSafeArea()
                    .opacity(state == .ready ? 1 : 0)
            }
            switch state {
            case .loading:
                VStack(spacing: 14) {
                    Image("Logo").resizable().frame(width: 72, height: 72).clipShape(RoundedRectangle(cornerRadius: 18))
                    ProgressView().tint(Palette.leaf)
                }
            case .failed(let message):
                ErrorView(message: message, address: serverURL, retry: retry, settings: { showSettings = true })
            case .ready:
                EmptyView()
            }
        }
        .sheet(isPresented: $showSettings) {
            SettingsView(address: $serverURL) {
                showSettings = false
                retry()
            }
            .presentationDetents([.medium])
        }
        .onAppear {
            if ServerAddress.url(from: serverURL) == nil { state = .failed("Неверный адрес сервера") }
        }
    }

    private func retry() {
        state = .loading
        reloadToken += 1
    }
}

struct ErrorView: View {
    let message: String
    let address: String
    let retry: () -> Void
    let settings: () -> Void

    var body: some View {
        VStack(spacing: 16) {
            Image(systemName: "wifi.exclamationmark")
                .font(.system(size: 32, weight: .semibold))
                .foregroundStyle(Palette.leaf)
                .frame(width: 72, height: 72)
                .background(Palette.sage, in: Circle())
            Text("Сервер недоступен")
                .font(.title2.bold())
                .foregroundStyle(Palette.ink)
            Text(message)
                .font(.subheadline)
                .foregroundStyle(Palette.muted)
                .multilineTextAlignment(.center)
            Text(address)
                .font(.footnote.monospaced())
                .foregroundStyle(Palette.muted)
            Button(action: retry) {
                Label("Повторить", systemImage: "arrow.clockwise")
                    .font(.headline)
                    .frame(maxWidth: .infinity, minHeight: 52)
            }
            .buttonStyle(.borderedProminent)
            .tint(Palette.leaf)
            .clipShape(RoundedRectangle(cornerRadius: 16))
            Button("Адрес сервера", action: settings)
                .font(.headline)
                .foregroundStyle(Palette.leaf)
                .frame(minHeight: 44)
        }
        .padding(28)
    }
}

struct SettingsView: View {
    @Binding var address: String
    let done: () -> Void
    @State private var draft = ""

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("http://192.168.1.10:8080", text: $draft)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                } header: {
                    Text("Адрес сервера")
                } footer: {
                    Text("В симуляторе подходит http://localhost:8080. На iPhone укажите IP компьютера, на котором запущен Spring Boot (тот же Wi‑Fi). Открыть это окно в приложении: долгое нажатие тремя пальцами.")
                }
                Section {
                    Button("По умолчанию") { draft = ServerAddress.defaultValue }
                }
            }
            .navigationTitle("Подключение")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Сохранить") {
                        address = ServerAddress.normalize(draft)
                        done()
                    }
                    .disabled(ServerAddress.url(from: ServerAddress.normalize(draft)) == nil)
                }
            }
        }
        .onAppear { draft = address }
        .tint(Palette.leaf)
    }
}
