# Signing key management

The release signing identity is created on the first successful packaging build and reused on subsequent builds. The build script defaults to `%LOCALAPPDATA%\MyBandPersonal\signing`. It stores `myband-personal-release.p12` and a `password.dpapi` encrypted to this Windows account. The APK output includes the public signing certificate. Private files remain outside the repository and the result folder.

Keep a private offline backup of the PKCS#12 keystore and a separate password-manager record of its password. On the original Windows account you can load the DPAPI password into the clipboard for pasting into your password manager and clear it immediately afterwards.

```powershell
$myBandPassword = Get-Content "$env:LOCALAPPDATA\MyBandPersonal\signing\password.dpapi" -Raw | ConvertTo-SecureString
Set-Clipboard ([System.Net.NetworkCredential]::new('', $myBandPassword).Password)
# Paste into your password manager and then clear the clipboard.
Set-Clipboard ''
Remove-Variable myBandPassword
```

On a replacement computer, restore the PKCS#12 file under your signing directory. Supply the saved password to the packaging process as the `MYBAND_SIGNING_PASSWORD` environment variable and pass `-SigningDir` if the location differs from the default. Clear the environment variable after the build. Android requires the original signing identity to update an existing release installation.
