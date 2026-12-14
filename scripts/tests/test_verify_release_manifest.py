from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from verify_release_manifest import verify_manifest

VALID = """<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.sl.uptivue">
<permission android:name="com.sl.uptivue.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" android:protectionLevel="signature"/>
<uses-permission android:name="com.sl.uptivue.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"/>
<uses-permission android:name="android.permission.INTERNET"/>
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>
<application android:allowBackup="false" android:fullBackupContent="false" android:usesCleartextTraffic="false"
android:dataExtractionRules="@xml/data_extraction_rules">
<activity android:name=".MainActivity" android:exported="true"><intent-filter>
<action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/>
</intent-filter></activity>
<receiver android:name="androidx.profileinstaller.ProfileInstallReceiver" android:exported="true"
android:permission="android.permission.DUMP"><intent-filter>
<action android:name="androidx.profileinstaller.action.INSTALL_PROFILE"/>
</intent-filter></receiver>
<provider android:name="androidx.startup.InitializationProvider" android:exported="false"/>
<service android:name=".data.notification.NotificationObservationService" android:exported="false"
android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"><intent-filter>
<action android:name="android.service.notification.NotificationListenerService"/>
</intent-filter></service>
</application></manifest>"""


class ManifestPolicyTest(unittest.TestCase):
    def test_valid(self):
        report = verify_manifest(VALID)
        self.assertEqual(len(report["components"]), 4)
        self.assertIn("android.permission.INTERNET", report["permissions"])
        self.assertIn("android.permission.ACCESS_NETWORK_STATE", report["permissions"])

    def test_security_attributes(self):
        for attribute in ("allowBackup", "fullBackupContent", "usesCleartextTraffic"):
            with self.subTest(attribute=attribute), self.assertRaises(ValueError):
                verify_manifest(VALID.replace(f'android:{attribute}="false"', f'android:{attribute}="true"'))
        for addition in ('android:debuggable="true"', 'android:testOnly="true"',
                         'android:backupAgent=".Backup"', 'android:networkSecurityConfig="@xml/unsafe"'):
            with self.subTest(addition=addition), self.assertRaises(ValueError):
                verify_manifest(VALID.replace("<application ", "<application " + addition + " "))
        with self.assertRaises(ValueError):
            verify_manifest(VALID.replace('android:dataExtractionRules="@xml/data_extraction_rules"', ""))

    def test_permissions(self):
        for modified in (VALID.replace("</manifest>", '<uses-permission android:name="android.permission.INTERNET"/></manifest>'),
                         VALID.replace("</manifest>", '<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION"/></manifest>'),
                         VALID.replace('<uses-permission android:name="android.permission.INTERNET"/>', ''),
                         VALID.replace('<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>', ''),
                         VALID.replace('android:name="android.permission.INTERNET"/>',
                                       'android:name="android.permission.INTERNET" android:maxSdkVersion="32"/>'),
                         VALID.replace('protectionLevel="signature"', 'protectionLevel="normal"'),
                         VALID.replace("android.permission.DUMP", "android.permission.INTERNET")):
            with self.assertRaises(ValueError):
                verify_manifest(modified)

    def test_export_and_uri_grants(self):
        for addition in ('<service android:name=".Unexpected" android:exported="true"/>',
                         '<provider android:name=".Unexpected" android:exported="false" android:grantUriPermissions="true"/>',
                         '<provider android:name=".Unexpected" android:exported="false"><grant-uri-permission android:path="/x"/></provider>',
                         '<receiver android:name=".Unexpected"><intent-filter/></receiver>'):
            with self.assertRaises(ValueError):
                verify_manifest(VALID.replace("</application>", addition + "</application>"))
        with self.assertRaises(ValueError):
            verify_manifest(VALID.replace("android.intent.action.MAIN", "android.intent.action.VIEW"))

    def test_notification_listener_policy(self):
        for modified in (VALID.replace('android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"', ''),
                         VALID.replace('android:name=".data.notification.NotificationObservationService" android:exported="false"',
                                       'android:name=".data.notification.NotificationObservationService" android:exported="true"'),
                         VALID.replace('android:name="android.service.notification.NotificationListenerService"',
                                       'android:name="android.intent.action.VIEW"'),
                         VALID.replace('android:name=".data.notification.NotificationObservationService"',
                                       'android:name=".data.notification.NotificationObservationService" android:process=":other"')):
            with self.assertRaises(ValueError):
                verify_manifest(modified)
