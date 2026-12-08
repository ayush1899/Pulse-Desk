' Double-click launcher for PulseDesk (minimal console flash).
Set sh = CreateObject("WScript.Shell")
Set fso = CreateObject("Scripting.FileSystemObject")
root = fso.GetParentFolderName(WScript.ScriptFullName)
cmd = "powershell -NoProfile -ExecutionPolicy Bypass -File """ & root & "\Launch-PulseDesk.ps1"""
sh.Run cmd, 1, False
