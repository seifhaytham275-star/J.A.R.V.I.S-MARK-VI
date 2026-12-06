import json
import sys
from PySide6.QtCore import Qt, QThread, Signal
from PySide6.QtWidgets import (
    QApplication, QMainWindow, QWidget, QVBoxLayout, QHBoxLayout, QLabel,
    QTextEdit, QLineEdit, QPushButton, QComboBox, QDialog, QFormLayout,
    QMessageBox, QTabWidget, QListWidget, QInputDialog
)
from jarvis.ai import chat, OpenRouterError
from jarvis.config import APP_NAME, DEFAULT_MODEL, get_api_key, save_api_key, save_model
from jarvis.memory import MemoryStore
from jarvis.mcp_manager import load_servers, save_servers, list_tools, call_tool

SYSTEM_PROMPT = (
    "You are J.A.R.V.I.S., a capable, concise desktop AI assistant. "
    "Use a composed, precise British-assistant tone. Be honest about limitations. "
    "Never claim to have performed an action unless a connected tool confirms it. "
    "Do not invent MCP tools or tool results. Ask before consequential actions."
)

STYLE = """
QMainWindow, QWidget { background: #07111d; color: #d8e9f7; font-family: 'Segoe UI'; font-size: 10pt; }
QLabel#title { color: #6edcff; font-size: 20pt; font-weight: 700; letter-spacing: 3px; }
QLabel#muted { color: #6f91a8; }
QTextEdit, QLineEdit, QListWidget, QComboBox { background: #0b1b2a; border: 1px solid #17445c; border-radius: 8px; padding: 9px; color: #e5f5ff; }
QPushButton { background: #10344a; border: 1px solid #23789a; border-radius: 8px; padding: 9px 16px; color: #bdeeff; font-weight: 600; }
QPushButton:hover { background: #17506a; }
QPushButton#primary { background: #087da5; color: white; }
QTabWidget::pane { border: 1px solid #17445c; border-radius: 8px; }
QTabBar::tab { background: #0b1b2a; padding: 10px 18px; margin-right: 3px; }
QTabBar::tab:selected { color: #6edcff; border-bottom: 2px solid #6edcff; }
"""

class Worker(QThread):
    done = Signal(str)
    failed = Signal(str)
    def __init__(self, messages, model):
        super().__init__()
        self.messages, self.model = messages, model
    def run(self):
        try:
            self.done.emit(chat(self.messages, self.model))
        except Exception as exc:
            self.failed.emit(str(exc))

class SetupDialog(QDialog):
    def __init__(self, parent=None):
        super().__init__(parent)
        self.setWindowTitle("JARVIS first-run setup")
        self.setMinimumWidth(460)
        layout = QVBoxLayout(self)
        layout.addWidget(QLabel("INITIALISE J.A.R.V.I.S."))
        layout.addWidget(QLabel("Enter your OpenRouter API key. It will be saved locally in .env."))
        self.key = QLineEdit()
        self.key.setEchoMode(QLineEdit.Password)
        self.key.setPlaceholderText("sk-or-...")
        layout.addWidget(self.key)
        save = QPushButton("SAVE KEY & CONTINUE")
        save.setObjectName("primary")
        save.clicked.connect(self.accept)
        layout.addWidget(save)
    def value(self):
        return self.key.text().strip()

class SettingsDialog(QDialog):
    def __init__(self, parent):
        super().__init__(parent)
        self.setWindowTitle("JARVIS Settings")
        self.setMinimumWidth(520)
        self.tabs = QTabWidget()
        root = QVBoxLayout(self)
        root.addWidget(self.tabs)
        ai_tab = QWidget()
        form = QFormLayout(ai_tab)
        self.key = QLineEdit()
        self.key.setEchoMode(QLineEdit.Password)
        self.key.setPlaceholderText("Leave blank to keep the saved key")
        self.model = QLineEdit(DEFAULT_MODEL)
        form.addRow("OpenRouter API key", self.key)
        form.addRow("Default model ID", self.model)
        self.tabs.addTab(ai_tab, "AI")
        mcp_tab = QWidget()
        mcp_layout = QVBoxLayout(mcp_tab)
        self.servers = QListWidget()
        self.refresh_servers()
        mcp_layout.addWidget(self.servers)
        row = QHBoxLayout()
        add = QPushButton("Add server")
        remove = QPushButton("Remove selected")
        add.clicked.connect(self.add_server)
        remove.clicked.connect(self.remove_server)
        row.addWidget(add); row.addWidget(remove)
        mcp_layout.addLayout(row)
        mcp_layout.addWidget(QLabel("MCP servers use local stdio processes. Add only servers you trust."))
        self.tabs.addTab(mcp_tab, "MCP")
        save = QPushButton("SAVE SETTINGS")
        save.setObjectName("primary")
        save.clicked.connect(self.accept)
        root.addWidget(save)
    def refresh_servers(self):
        self.servers.clear()
        for name, cfg in load_servers().items():
            self.servers.addItem(f"{name} — {cfg.get('command', '')}")
    def add_server(self):
        name, ok = QInputDialog.getText(self, "MCP server", "Server name:")
        if not ok or not name.strip(): return
        command, ok = QInputDialog.getText(self, "MCP server", "Executable command:")
        if not ok or not command.strip(): return
        args_text, ok = QInputDialog.getText(self, "MCP server", "Arguments (JSON array, e.g. [\"server.py\"]):", text="[]")
        if not ok: return
        try:
            args = json.loads(args_text)
            if not isinstance(args, list) or not all(isinstance(x, str) for x in args):
                raise ValueError("Arguments must be a JSON array of strings.")
        except Exception as exc:
            QMessageBox.warning(self, "Invalid arguments", str(exc)); return
        data = load_servers()
        data[name.strip()] = {"command": command.strip(), "args": args}
        save_servers(data)
        self.refresh_servers()
    def remove_server(self):
        item = self.servers.currentItem()
        if not item: return
        name = item.text().split(" — ", 1)[0]
        data = load_servers(); data.pop(name, None); save_servers(data)
        self.refresh_servers()

class JarvisWindow(QMainWindow):
    def __init__(self):
        super().__init__()
        self.memory = MemoryStore()
        self.setWindowTitle(APP_NAME)
        self.resize(1180, 780)
        self.model = DEFAULT_MODEL
        self.worker = None
        self._build_ui()
        self._load_history()
        if not get_api_key():
            self.first_run_setup()

    def _build_ui(self):
        central = QWidget(); self.setCentralWidget(central)
        root = QVBoxLayout(central)
        header = QHBoxLayout()
        title = QLabel("J.A.R.V.I.S.  /  MARK VI"); title.setObjectName("title")
        self.status = QLabel("● SYSTEM ONLINE"); self.status.setObjectName("muted")
        settings = QPushButton("SETTINGS"); settings.clicked.connect(self.open_settings)
        header.addWidget(title); header.addStretch(); header.addWidget(self.status); header.addWidget(settings)
        root.addLayout(header)
        sub = QLabel("JUST A RATHER VERY INTELLIGENT SYSTEM"); sub.setObjectName("muted")
        root.addWidget(sub)
        self.tabs = QTabWidget(); root.addWidget(self.tabs, 1)
        chat_tab = QWidget(); chat_layout = QVBoxLayout(chat_tab)
        model_row = QHBoxLayout()
        self.model_box = QComboBox(); self.model_box.setEditable(True)
        self.model_box.addItems([self.model, "anthropic/claude-3.7-sonnet", "google/gemini-2.5-flash", "openai/gpt-4.1-mini"])
        self.model_box.setCurrentText(self.model)
        model_row.addWidget(QLabel("MODEL")); model_row.addWidget(self.model_box, 1)
        chat_layout.addLayout(model_row)
        self.transcript = QTextEdit(); self.transcript.setReadOnly(True)
        chat_layout.addWidget(self.transcript, 1)
        input_row = QHBoxLayout()
        self.input = QLineEdit(); self.input.setPlaceholderText("Ask JARVIS anything...")
        self.input.returnPressed.connect(self.send_message)
        send = QPushButton("TRANSMIT"); send.setObjectName("primary"); send.clicked.connect(self.send_message)
        input_row.addWidget(self.input, 1); input_row.addWidget(send)
        chat_layout.addLayout(input_row)
        self.tabs.addTab(chat_tab, "CHAT")
        mcp_tab = QWidget(); mcp_layout = QVBoxLayout(mcp_tab)
        self.tool_list = QListWidget()
        refresh = QPushButton("DISCOVER MCP TOOLS"); refresh.clicked.connect(self.discover_tools)
        run_tool = QPushButton("RUN SELECTED TOOL"); run_tool.clicked.connect(self.run_selected_tool)
        mcp_layout.addWidget(QLabel("Connected server tools")); mcp_layout.addWidget(self.tool_list, 1)
        mcp_layout.addWidget(refresh); mcp_layout.addWidget(run_tool)
        self.tabs.addTab(mcp_tab, "MCP CONTROL")
        memory_tab = QWidget(); memory_layout = QVBoxLayout(memory_tab)
        self.notes = QListWidget(); self.refresh_notes()
        add_note = QPushButton("ADD MEMORY NOTE"); add_note.clicked.connect(self.add_note)
        memory_layout.addWidget(self.notes, 1); memory_layout.addWidget(add_note)
        self.tabs.addTab(memory_tab, "MEMORY")
        self.setStyleSheet(STYLE)

    def _load_history(self):
        for item in self.memory.recent_messages(30):
            self._append(item["role"].upper(), item["content"])

    def _append(self, who, text):
        safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>")
        self.transcript.append(f'<b style="color:#6edcff">{who}</b><br>{safe}<br><br>')

    def first_run_setup(self):
        dialog = SetupDialog(self)
        if dialog.exec() == QDialog.Accepted and dialog.value():
            save_api_key(dialog.value())
            self.status.setText("● API KEY SAVED")
        else:
            self.status.setText("● SETUP REQUIRED")

    def send_message(self):
        text = self.input.text().strip()
        if not text or self.worker and self.worker.isRunning(): return
        if not get_api_key():
            self.first_run_setup()
            if not get_api_key(): return
        self.input.clear()
        self._append("YOU", text)
        self.memory.add_message("user", text)
        messages = [{"role": "system", "content": SYSTEM_PROMPT}]
        notes = self.memory.notes()
        if notes:
            messages.append({"role": "system", "content": "User-approved memory notes:\n" + "\n".join(notes)})
        messages.extend(self.memory.recent_messages(16))
        self.status.setText("● THINKING")
        self.worker = Worker(messages, self.model_box.currentText().strip() or self.model)
        self.worker.done.connect(self.on_reply)
        self.worker.failed.connect(self.on_error)
        self.worker.start()

    def on_reply(self, answer):
        self.memory.add_message("assistant", answer)
        self._append("JARVIS", answer)
        self.status.setText("● SYSTEM ONLINE")

    def on_error(self, error):
        self._append("SYSTEM", error)
        self.status.setText("● ATTENTION REQUIRED")

    def open_settings(self):
        dialog = SettingsDialog(self)
        if dialog.exec() == QDialog.Accepted:
            if dialog.key.text().strip(): save_api_key(dialog.key.text())
            if dialog.model.text().strip():
                self.model = dialog.model.text().strip()
                save_model(self.model)
                self.model_box.setCurrentText(self.model)

    def discover_tools(self):
        self.tool_list.clear()
        servers = load_servers()
        if not servers:
            self.tool_list.addItem("No MCP servers configured. Open Settings → MCP.")
            return
        for server_name in servers:
            try:
                for tool in list_tools(server_name):
                    item = f"{server_name} :: {tool['name']} — {tool['description']}"
                    self.tool_list.addItem(item)
            except Exception as exc:
                self.tool_list.addItem(f"{server_name} :: CONNECTION ERROR — {exc}")

    def run_selected_tool(self):
        item = self.tool_list.currentItem()
        if not item or " :: " not in item.text(): return
        server_name, rest = item.text().split(" :: ", 1)
        tool_name = rest.split(" — ", 1)[0]
        confirm = QMessageBox.question(self, "Confirm MCP tool", f"Run {server_name} / {tool_name}?\nOnly continue if you trust this server and understand the action.")
        if confirm != QMessageBox.Yes: return
        try:
            tools = {t["name"]: t for t in list_tools(server_name)}
            schema = tools[tool_name].get("inputSchema", {})
            raw, ok = QInputDialog.getMultiLineText(self, "Tool arguments", "Enter JSON arguments:", json.dumps(schema.get("properties", {}) and {}, indent=2))
            if not ok: return
            args = json.loads(raw or "{}")
            result = call_tool(server_name, tool_name, args)
            self._append("MCP RESULT", str(result))
        except Exception as exc:
            QMessageBox.critical(self, "MCP error", str(exc))

    def add_note(self):
        note, ok = QInputDialog.getText(self, "Memory note", "What should JARVIS remember?")
        if ok and note.strip():
            self.memory.add_note(note.strip()); self.refresh_notes()
    def refresh_notes(self):
        if hasattr(self, "notes"):
            self.notes.clear()
            self.notes.addItems(self.memory.notes())

def launch():
    app = QApplication(sys.argv)
    app.setApplicationName(APP_NAME)
    window = JarvisWindow()
    window.show()
    return app.exec()
