---
status: accepted
---
# The Settings guard covers permission screens only

In the Strong layer the guard acts only on permission screens (Accessibility, Device Admin, VPN, Usage Access, Private DNS), matched by package and activity name, never by on-screen text. It never touches the Uninstall screen and stands down while a removal countdown runs, so protection cannot trap the user.
