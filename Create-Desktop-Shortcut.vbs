Set oWS = WScript.CreateObject("WScript.Shell")
sLinkFile = oWS.SpecialFolders("Desktop") & "\ConnectFlow CRM.lnk"
Set oLink = oWS.CreateShortcut(sLinkFile)
oLink.TargetPath = "D:\CRM-BACKEND12\Auto-Connect.bat"
oLink.WorkingDirectory = "D:\CRM-BACKEND12"
oLink.Description = "ConnectFlow CRM - 1-Click Launch & Connect"
oLink.IconLocation = "shell32.dll, 15"
oLink.Save
WScript.Echo "ConnectFlow CRM Desktop Shortcut created successfully on your Desktop!"
