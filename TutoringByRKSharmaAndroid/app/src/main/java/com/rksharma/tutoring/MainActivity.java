package com.rksharma.tutoring;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebSettings;
import android.widget.Toast;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldValue;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity {
    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;
    private static final int FILE_CHOOSER = 101;
    private static final int MEDIA_PERMISSION = 102;
    private PermissionRequest pendingWebPermission;
    private FirebaseAuth auth;
    private FirebaseFirestore firestore;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        auth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
        webView = new WebView(this);
        setContentView(webView);
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(false);
        webView.addJavascriptInterface(new FirebaseBridge(), "AndroidFirebase");
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                // Keep the JavaScript bridge restricted to the bundled local app.
                // Open every external URL in the system browser instead of this WebView.
                if (url.startsWith("file:///android_asset/")) return false;
                if (url.startsWith("https://") || url.startsWith("http://")) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) {}
                }
                return true;
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent = params.createIntent();
                try { startActivityForResult(intent, FILE_CHOOSER); }
                catch (Exception e) { fileCallback = null; Toast.makeText(MainActivity.this, "File picker unavailable", Toast.LENGTH_SHORT).show(); return false; }
                return true;
            }
            @Override public void onPermissionRequest(PermissionRequest request) {
                pendingWebPermission = request;
                if (hasMediaPermissions()) request.grant(request.getResources());
                else ActivityCompat.requestPermissions(MainActivity.this,
                    new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, MEDIA_PERMISSION);
            }
        });
        if (savedInstanceState == null) webView.loadUrl("file:///android_asset/index.html");
        else webView.restoreState(savedInstanceState);
    }

    private class FirebaseBridge {
        @JavascriptInterface public void signIn(String email, String password, String callbackId) {
            auth.signInWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(result -> {
                    String uid = result.getUser().getUid();
                    firestore.collection("users").document(uid).get()
                        .addOnSuccessListener(doc -> {
                            if (!doc.exists()) {
                                auth.signOut();
                                respond(callbackId, error("Your account profile was not found. Contact the administrator."));
                                return;
                            }
                            Map<String,Object> data = doc.getData();
                            String role = String.valueOf(data.get("role"));
                            String status = String.valueOf(data.get("status"));
                            boolean approved = Boolean.TRUE.equals(data.get("approved")) && "approved".equals(status);
                            if (!approved || !("admin".equals(role) || "teacher".equals(role) || "student".equals(role))) {
                                auth.signOut();
                                respond(callbackId, error("Your account is awaiting administrator approval."));
                                return;
                            }
                            try {
                                JSONObject profile = new JSONObject();
                                profile.put("uid", uid);
                                profile.put("email", result.getUser().getEmail());
                                profile.put("name", String.valueOf(data.getOrDefault("name", "User")));
                                profile.put("role", role);
                                profile.put("batchIds", new org.json.JSONArray((java.util.List<?>) data.getOrDefault("batchIds", new java.util.ArrayList<>())));
                                JSONObject out = new JSONObject();
                                out.put("success", true);
                                out.put("profile", profile);
                                respond(callbackId, out.toString());
                            } catch (Exception e) {
                                auth.signOut();
                                respond(callbackId, error("Could not read your account profile."));
                            }
                        })
                        .addOnFailureListener(e -> { auth.signOut(); respond(callbackId, error(message(e))); });
                })
                .addOnFailureListener(e -> respond(callbackId, error(message(e))));
        }

        @JavascriptInterface public void register(String name, String email, String password, String callbackId) {
            auth.createUserWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(result -> {
                    String uid = result.getUser().getUid();
                    Map<String,Object> profile = new HashMap<>();
                    profile.put("name", name.trim());
                    profile.put("email", email.trim());
                    profile.put("role", "student");
                    profile.put("approved", false);
                    profile.put("status", "pending");
                    profile.put("createdAt", FieldValue.serverTimestamp());
                    profile.put("batchIds", new java.util.ArrayList<String>());
                    firestore.collection("users").document(uid).set(profile)
                        .addOnSuccessListener(v -> {
                            auth.signOut();
                            respond(callbackId, success("Registration submitted. Your account will work after administrator approval."));
                        })
                        .addOnFailureListener(e -> { auth.getCurrentUser().delete(); respond(callbackId, error(message(e))); });
                })
                .addOnFailureListener(e -> respond(callbackId, error(message(e))));
        }

        @JavascriptInterface public void listPendingStudents(String callbackId) {
            com.google.firebase.auth.FirebaseUser current = auth.getCurrentUser();
            if (current == null) { respond(callbackId, error("Please sign in again.")); return; }
            String adminUid = current.getUid();
            firestore.collection("users").document(adminUid).get().addOnSuccessListener(adminDoc -> {
                Map<String,Object> adminData = adminDoc.getData();
                if (adminData == null || !"admin".equals(adminData.get("role"))
                    || !Boolean.TRUE.equals(adminData.get("approved")) || !"approved".equals(adminData.get("status"))) {
                    respond(callbackId, error("Administrator permission required.")); return;
                }
                firestore.collection("users").whereEqualTo("role", "student").get().addOnSuccessListener(snapshot -> {
                        try {
                            org.json.JSONArray users = new org.json.JSONArray();
                            for (com.google.firebase.firestore.QueryDocumentSnapshot doc : snapshot) {
                                if (!Boolean.FALSE.equals(doc.get("approved"))) continue;
                                JSONObject user = new JSONObject();
                                user.put("uid", doc.getId());
                                user.put("name", String.valueOf(doc.getData().getOrDefault("name", "Student")));
                                user.put("email", String.valueOf(doc.getData().getOrDefault("email", "")));
                                user.put("status", String.valueOf(doc.getData().getOrDefault("status", "pending")));
                                users.put(user);
                            }
                            JSONObject out = new JSONObject();
                            out.put("success", true); out.put("users", users);
                            respond(callbackId, out.toString());
                        } catch (Exception e) { respond(callbackId, error("Could not format student list.")); }
                    }).addOnFailureListener(e -> respond(callbackId, error(message(e))));
            }).addOnFailureListener(e -> respond(callbackId, error(message(e))));
        }

        @JavascriptInterface public void setStudentApproval(String studentUid, boolean approved, String callbackId) {
            com.google.firebase.auth.FirebaseUser current = auth.getCurrentUser();
            if (current == null) { respond(callbackId, error("Please sign in again.")); return; }
            String adminUid = current.getUid();
            firestore.collection("users").document(adminUid).get().addOnSuccessListener(adminDoc -> {
                Map<String,Object> adminData = adminDoc.getData();
                if (adminData == null || !"admin".equals(adminData.get("role"))
                    || !Boolean.TRUE.equals(adminData.get("approved")) || !"approved".equals(adminData.get("status"))) {
                    respond(callbackId, error("Administrator permission required.")); return;
                }
                Map<String,Object> changes = new HashMap<>();
                changes.put("approved", approved);
                changes.put("status", approved ? "approved" : "rejected");
                firestore.collection("users").document(studentUid).update(changes)
                    .addOnSuccessListener(v -> respond(callbackId, success(approved ? "Student approved successfully." : "Student rejected.")))
                    .addOnFailureListener(e -> respond(callbackId, error(message(e))));
            }).addOnFailureListener(e -> respond(callbackId, error(message(e))));
        }

        @JavascriptInterface public void createBatch(String name, String course, String callbackId) {
            com.google.firebase.auth.FirebaseUser current = auth.getCurrentUser();
            if (current == null) { respond(callbackId, error("Please sign in again.")); return; }
            String adminUid = current.getUid();
            firestore.collection("users").document(adminUid).get().addOnSuccessListener(adminDoc -> {
                Map<String,Object> adminData = adminDoc.getData();
                if (adminData == null || !"admin".equals(adminData.get("role"))
                    || !Boolean.TRUE.equals(adminData.get("approved")) || !"approved".equals(adminData.get("status"))) {
                    respond(callbackId, error("Administrator permission required.")); return;
                }
                String cleanName = name == null ? "" : name.trim();
                if (cleanName.isEmpty()) { respond(callbackId, error("Enter a batch name.")); return; }
                String batchId = java.util.UUID.randomUUID().toString().replace("-", "");
                Map<String,Object> batch = new HashMap<>();
                batch.put("name", cleanName);
                batch.put("course", course == null ? "" : course.trim());
                batch.put("teacherIds", new java.util.ArrayList<String>());
                batch.put("studentIds", new java.util.ArrayList<String>());
                batch.put("createdBy", adminUid);
                batch.put("createdAt", com.google.firebase.Timestamp.now());
                firestore.collection("batches").document(batchId).set(batch)
                    .addOnSuccessListener(v -> {
                        try {
                            JSONObject out = new JSONObject();
                            out.put("success", true); out.put("batchId", batchId);
                            respond(callbackId, out.toString());
                        } catch (Exception e) { respond(callbackId, error("Batch created, but response could not be prepared.")); }
                    }).addOnFailureListener(e -> respond(callbackId, error(message(e))));
            }).addOnFailureListener(e -> respond(callbackId, error(message(e))));
        }

        @JavascriptInterface public void signOut() { runOnUiThread(() -> auth.signOut()); }
    }

    private String message(Exception e) {
        String m = e.getLocalizedMessage();
        return m == null ? "Firebase request failed." : m;
    }
    private String error(String message) {
        try { JSONObject o = new JSONObject(); o.put("success", false); o.put("message", message); return o.toString(); }
        catch (Exception ignored) { return "{\"success\":false}"; }
    }
    private String success(String message) {
        try { JSONObject o = new JSONObject(); o.put("success", true); o.put("message", message); return o.toString(); }
        catch (Exception ignored) { return "{\"success\":true}"; }
    }
    private void respond(String callbackId, String payload) {
        runOnUiThread(() -> {
            if (webView != null) webView.evaluateJavascript(
                "window.onNativeAuthResult && window.onNativeAuthResult(" + callbackId + "," + JSONObject.quote(payload) + ")", null);
        });
    }

    private boolean hasMediaPermissions() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
               ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == MEDIA_PERMISSION && pendingWebPermission != null) {
            if (hasMediaPermissions()) pendingWebPermission.grant(pendingWebPermission.getResources());
            else pendingWebPermission.deny();
            pendingWebPermission = null;
        }
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER && fileCallback != null) {
            Uri[] result = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            fileCallback.onReceiveValue(result);
            fileCallback = null;
        }
    }
    @Override protected void onSaveInstanceState(Bundle outState) { super.onSaveInstanceState(outState); webView.saveState(outState); }
    @Override public void onBackPressed() { if (webView != null && webView.canGoBack()) webView.goBack(); else super.onBackPressed(); }
    @Override protected void onDestroy() { if (webView != null) webView.destroy(); super.onDestroy(); }
}