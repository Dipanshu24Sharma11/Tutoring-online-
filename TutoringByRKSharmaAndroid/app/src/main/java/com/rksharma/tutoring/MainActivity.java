package com.rksharma.tutoring;

import android.Manifest;
import android.app.Activity;
import android.os.Build;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.atomic.AtomicBoolean;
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
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.StorageMetadata;
import android.util.Log;
import android.util.Base64;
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
    private final Map<String, ListenerRegistration> roomChatListeners = new HashMap<>();
    private final Map<String, ListenerRegistration> batchChatListeners = new HashMap<>();
    private final Map<String, ListenerRegistration> batchPresenceListeners = new HashMap<>();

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

    private interface AdminAction { void run(Map<String,Object> profile); }
    private interface MeetingAction { void run(com.google.firebase.firestore.DocumentSnapshot meeting, Map<String,Object> profile); }
    private class FirebaseBridge {
        @JavascriptInterface public void signIn(String email, String password, String callbackId) {
            Log.i("FirebaseLoginDiag", "signIn bridge entered; firebaseApps=" + FirebaseApp.getApps(MainActivity.this).size()
                + "; projectId=" + FirebaseApp.getInstance().getOptions().getProjectId()
                + "; package=" + getPackageName());
            Handler handler = new Handler(Looper.getMainLooper());
            AtomicBoolean authFinished = new AtomicBoolean(false);
            handler.postDelayed(() -> {
                if (authFinished.compareAndSet(false, true)) {
                    Log.e("FirebaseLoginDiag", "Firebase Authentication task did not complete within 30 seconds. projectId=" + FirebaseApp.getInstance().getOptions().getProjectId());
                    respond(callbackId, error("Firebase Authentication timed out after 30 seconds. No Authentication success or failure callback was received. Check Firebase Auth request diagnostics; this is before Firestore profile access."));
                }
            }, 30000);
            auth.signInWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(result -> {
                    if (!authFinished.compareAndSet(false, true)) return;
                    Log.i("FirebaseLoginDiag", "Firebase Authentication succeeded; starting Firestore profile read.");
                    String uid = result.getUser().getUid();
                    AtomicBoolean profileFinished = new AtomicBoolean(false);
                    handler.postDelayed(() -> {
                        if (profileFinished.compareAndSet(false, true)) {
                            Log.e("FirebaseLoginDiag", "Firestore profile read did not complete within 20 seconds.");
                            respond(callbackId, error("Firebase Authentication succeeded, but the Firestore user profile timed out after 20 seconds. Check Firestore connectivity and rules."));
                        }
                    }, 20000);
                    firestore.collection("users").document(uid).get()
                        .addOnSuccessListener(doc -> {
                            if (!profileFinished.compareAndSet(false, true)) return;
                            Log.i("FirebaseLoginDiag", "Firestore profile read succeeded.");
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
                        .addOnFailureListener(e -> {
                            if (!profileFinished.compareAndSet(false, true)) return;
                            Log.e("FirebaseLoginDiag", "Firestore profile read failed.", e);
                            auth.signOut();
                            respond(callbackId, error(message(e)));
                        });
                })
                .addOnFailureListener(e -> {
                    if (!authFinished.compareAndSet(false, true)) return;
                    String errorCode = e instanceof com.google.firebase.auth.FirebaseAuthException
                        ? ((com.google.firebase.auth.FirebaseAuthException) e).getErrorCode()
                        : e.getClass().getSimpleName();
                    Log.e("FirebaseLoginDiag", "Firebase Authentication failed; code=" + errorCode
                        + "; projectId=" + FirebaseApp.getInstance().getOptions().getProjectId(), e);
                    respond(callbackId, error("Firebase Authentication error (" + errorCode + "): " + message(e)));
                });
        }

        @JavascriptInterface public void register(String name, String email, String password, String mobile, String callbackId) {
            auth.createUserWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(result -> {
                    String uid = result.getUser().getUid();
                    Map<String,Object> profile = new HashMap<>();
                    profile.put("name", name.trim());
                    profile.put("email", email.trim());
                    profile.put("mobile", mobile.trim());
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

        private boolean adminProfile(Map<String,Object> p){return p!=null&&"admin".equals(p.get("role"))&&Boolean.TRUE.equals(p.get("approved"))&&"approved".equals(p.get("status"));}
        private void requireAdmin(String cb,AdminAction action){com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(d->{Map<String,Object> p=d.getData();if(!adminProfile(p)){respond(cb,error("Administrator permission required."));return;}action.run(p);}).addOnFailureListener(e->respond(cb,error(message(e))));}
        private void listUserBatchDocs(String cb,java.util.List<String> ids,int i,org.json.JSONArray out){if(i>=ids.size()){try{JSONObject r=new JSONObject();r.put("success",true);r.put("batches",out);respond(cb,r.toString());}catch(Exception e){respond(cb,error("Could not format batches."));}return;}firestore.collection("batches").document(ids.get(i)).get().addOnSuccessListener(d->{if(d.exists())try{JSONObject b=new JSONObject();b.put("id",d.getId());b.put("name",d.getString("name"));b.put("course",d.getString("course"));out.put(b);}catch(Exception ignored){}listUserBatchDocs(cb,ids,i+1,out);}).addOnFailureListener(e->respond(cb,error(message(e))));}
        @JavascriptInterface public void listBatches(String cb){com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(d->{Map<String,Object> p=d.getData();if(p==null||!Boolean.TRUE.equals(p.get("approved"))||!"approved".equals(p.get("status"))){respond(cb,error("Approved account required."));return;}if("admin".equals(p.get("role"))){firestore.collection("batches").get().addOnSuccessListener(s->{org.json.JSONArray a=new org.json.JSONArray();for(com.google.firebase.firestore.QueryDocumentSnapshot x:s)try{JSONObject b=new JSONObject();b.put("id",x.getId());b.put("name",x.getString("name"));b.put("course",x.getString("course"));a.put(b);}catch(Exception ignored){}try{JSONObject r=new JSONObject();r.put("success",true);r.put("batches",a);respond(cb,r.toString());}catch(Exception e){respond(cb,error("Could not format batches."));}}).addOnFailureListener(e->respond(cb,error(message(e))));}else{java.util.List<String> ids=(java.util.List<String>)p.get("batchIds");listUserBatchDocs(cb,ids==null?new java.util.ArrayList<>():ids,0,new org.json.JSONArray());}}).addOnFailureListener(e->respond(cb,error(message(e))));}
        @JavascriptInterface public void createManagedUser(String name,String email,String password,String role,String batchId,String contact,String cb) {
            requireAdmin(cb, adminData -> {
                String cleanName = name == null ? "" : name.trim();
                String cleanEmail = email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
                if (cleanName.isEmpty() || !cleanEmail.contains("@") || password == null || password.length() < 6) {
                    respond(cb, error("Enter a name, valid email and password of at least 6 characters.")); return;
                }
                if (!java.util.Arrays.asList("student","teacher","admin").contains(role)) {
                    respond(cb, error("Invalid account role.")); return;
                }
                if (!"admin".equals(role) && (batchId == null || batchId.trim().isEmpty())) {
                    // Batch assignment is optional; the user can be assigned later from Batch Management.
                }
                FirebaseApp secondary = null;
                FirebaseAuth secondaryAuth = null;
                try {
                    String appName = "managed-user-" + java.util.UUID.randomUUID().toString();
                    secondary = FirebaseApp.initializeApp(MainActivity.this, FirebaseApp.getInstance().getOptions(), appName);
                    secondaryAuth = FirebaseAuth.getInstance(secondary);
                } catch (Exception e) {
                    respond(cb, error("Could not initialize the account creator: " + message(e))); return;
                }
                final FirebaseApp secondaryApp = secondary;
                final FirebaseAuth creator = secondaryAuth;
                creator.createUserWithEmailAndPassword(cleanEmail, password)
                    .addOnSuccessListener(result -> {
                        String newUid = result.getUser().getUid();
                        Map<String,Object> profile = new HashMap<>();
                        profile.put("name", cleanName);
                        profile.put("email", cleanEmail);
                        if (contact != null && !contact.trim().isEmpty()) profile.put("contact", contact.trim());
                        profile.put("role", role);
                        profile.put("approved", true);
                        profile.put("status", "approved");
                        profile.put("createdBy", auth.getCurrentUser() == null ? "" : auth.getCurrentUser().getUid());
                        profile.put("createdAt", FieldValue.serverTimestamp());
                        java.util.List<String> batchIds = new java.util.ArrayList<>();
                        if (!"admin".equals(role) && batchId != null && !batchId.trim().isEmpty()) batchIds.add(batchId.trim());
                        profile.put("batchIds", batchIds);
                        firestore.collection("users").document(newUid).set(profile)
                            .addOnSuccessListener(v -> {
                                if (!batchIds.isEmpty()) {
                                    String field = "teacher".equals(role) ? "teacherIds" : "studentIds";
                                    firestore.collection("batches").document(batchIds.get(0)).update(field, FieldValue.arrayUnion(newUid))
                                        .addOnSuccessListener(done -> {
                                            creator.signOut(); secondaryApp.delete();
                                            respond(cb, success("Firebase account and profile created."));
                                        })
                                        .addOnFailureListener(e -> {
                                            firestore.collection("users").document(newUid).delete();
                                            creator.signOut(); secondaryApp.delete();
                                            respond(cb, error("Auth account was created but batch assignment failed: " + message(e)));
                                        });
                                } else {
                                    creator.signOut(); secondaryApp.delete();
                                    respond(cb, success("Firebase account and profile created."));
                                }
                            })
                            .addOnFailureListener(e -> {
                                result.getUser().delete();
                                creator.signOut(); secondaryApp.delete();
                                respond(cb, error("Could not save the Firestore profile: " + message(e)));
                            });
                    })
                    .addOnFailureListener(e -> {
                        creator.signOut(); secondaryApp.delete();
                        respond(cb, error(message(e)));
                    });
            });
        }

        @JavascriptInterface public void listAllUsers(String cb) {
            requireAdmin(cb, p -> firestore.collection("users").get()
                .addOnSuccessListener(s -> {
                    try {
                        org.json.JSONArray a = new org.json.JSONArray();
                        for (com.google.firebase.firestore.QueryDocumentSnapshot d : s) {
                            JSONObject x = new JSONObject();
                            x.put("uid", d.getId());
                            x.put("name", String.valueOf(d.getData().getOrDefault("name", "User")));
                            x.put("email", String.valueOf(d.getData().getOrDefault("email", "")));
                            x.put("role", String.valueOf(d.getData().getOrDefault("role", "")));
                            x.put("status", String.valueOf(d.getData().getOrDefault("status", "pending")));
                            x.put("approved", Boolean.TRUE.equals(d.get("approved")));
                            Object ids = d.get("batchIds");
                            x.put("batchIds", ids instanceof java.util.List ? new org.json.JSONArray((java.util.Collection<?>) ids) : new org.json.JSONArray());
                            a.put(x);
                        }
                        JSONObject out = new JSONObject(); out.put("success", true); out.put("users", a);
                        respond(cb, out.toString());
                    } catch (Exception e) { respond(cb, error("Could not format account list.")); }
                }).addOnFailureListener(e -> respond(cb, error(message(e)))));
        }

        @JavascriptInterface public void listStaff(String cb){requireAdmin(cb,p->firestore.collection("users").whereEqualTo("role","teacher").get().addOnSuccessListener(s->sendUsers(cb,s)).addOnFailureListener(e->respond(cb,error(message(e)))));}
        @JavascriptInterface public void listStudents(String cb){requireAdmin(cb,p->firestore.collection("users").whereEqualTo("role","student").get().addOnSuccessListener(s->sendUsers(cb,s)).addOnFailureListener(e->respond(cb,error(message(e)))));}
        private void sendUsers(String cb,com.google.firebase.firestore.QuerySnapshot s){try{org.json.JSONArray a=new org.json.JSONArray();for(com.google.firebase.firestore.QueryDocumentSnapshot d:s){JSONObject x=new JSONObject();x.put("uid",d.getId());x.put("name",d.getString("name"));x.put("email",d.getString("email"));a.put(x);}JSONObject r=new JSONObject();r.put("success",true);r.put("users",a);respond(cb,r.toString());}catch(Exception e){respond(cb,error("Could not format user list."));}}
        @JavascriptInterface public void getUserBatches(String uid,String cb){requireAdmin(cb,p->firestore.collection("users").document(uid).get().addOnSuccessListener(d->{try{JSONObject r=new JSONObject();r.put("success",true);r.put("batchIds",new org.json.JSONArray((java.util.List<?>)d.getData().getOrDefault("batchIds",new java.util.ArrayList<>())));respond(cb,r.toString());}catch(Exception e){respond(cb,error("Could not read assignments."));}}).addOnFailureListener(e->respond(cb,error(message(e)))));}
        @JavascriptInterface public void setUserBatches(String targetUid,String batchIdsJson,String cb){requireAdmin(cb,adminData->{try{org.json.JSONArray a=new org.json.JSONArray(batchIdsJson);java.util.List<String> ids=new java.util.ArrayList<>();for(int i=0;i<a.length();i++){String id=a.getString(i);if(!ids.contains(id))ids.add(id);}firestore.collection("users").document(targetUid).get().addOnSuccessListener(user->{Map<String,Object> data=user.getData();if(data==null){respond(cb,error("User profile not found."));return;}String role=String.valueOf(data.get("role"));if(!"teacher".equals(role)&&!"student".equals(role)){respond(cb,error("Only teachers or students can be assigned to batches."));return;}java.util.List<String> old=(java.util.List<String>)data.get("batchIds");if(old==null)old=new java.util.ArrayList<>();com.google.firebase.firestore.WriteBatch batch=firestore.batch();for(String id:old){if(!ids.contains(id))batch.update(firestore.collection("batches").document(id),("teacher".equals(role)?"teacherIds":"studentIds"),FieldValue.arrayRemove(targetUid));}for(String id:ids){batch.update(firestore.collection("batches").document(id),("teacher".equals(role)?"teacherIds":"studentIds"),FieldValue.arrayUnion(targetUid));}batch.update(firestore.collection("users").document(targetUid),"batchIds",ids);batch.commit().addOnSuccessListener(v->respond(cb,success("Batch assignments saved."))).addOnFailureListener(e->respond(cb,error(message(e))));}).addOnFailureListener(e->respond(cb,error(message(e))));}catch(Exception e){respond(cb,error("Invalid batch selection."));}});}
        @JavascriptInterface public void createMeeting(String title,String batchId,String when,String description,String cb){com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}String uid=u.getUid();firestore.collection("users").document(uid).get().addOnSuccessListener(ud->{Map<String,Object> p=ud.getData();if(p==null||!Boolean.TRUE.equals(p.get("approved"))||!"approved".equals(p.get("status"))){respond(cb,error("Approved account required."));return;}String role=String.valueOf(p.get("role"));if(!"teacher".equals(role)&&!"admin".equals(role)){respond(cb,error("Only teachers and admins can schedule classes."));return;}firestore.collection("batches").document(batchId).get().addOnSuccessListener(bd->{if(!bd.exists()){respond(cb,error("Batch not found."));return;}java.util.List<String> teachers=(java.util.List<String>)bd.get("teacherIds");if(!"admin".equals(role)&&(teachers==null||!teachers.contains(uid))){respond(cb,error("You are not assigned to this batch."));return;}String room="RKSharma-"+java.util.UUID.randomUUID().toString().replace("-","");String join="https://meet.jit.si/"+room;Map<String,Object> m=new HashMap<>();m.put("title",title.trim());m.put("batchId",batchId);m.put("when",when);try{java.text.SimpleDateFormat iso=new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",java.util.Locale.US);iso.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));java.util.Date start=iso.parse(when);if(start==null||start.getTime()<=System.currentTimeMillis()-60000){respond(cb,error("Choose a future class start time."));return;}m.put("startAt",new com.google.firebase.Timestamp(start));m.put("expiresAt",new com.google.firebase.Timestamp(new java.util.Date(start.getTime()+3600000L)));}catch(Exception ex){respond(cb,error("Invalid class date/time."));return;}m.put("description",description);m.put("teacherId",uid);m.put("teacherName",String.valueOf(p.getOrDefault("name","Teacher")));m.put("roomName",room);m.put("joinUrl",join);m.put("status","scheduled");m.put("createdAt",com.google.firebase.Timestamp.now());firestore.collection("meetings").add(m).addOnSuccessListener(ref->{Map<String,Object> notice=new HashMap<>();notice.put("text","Upcoming class: "+title+" · "+when);notice.put("batchId",batchId);notice.put("by",String.valueOf(p.getOrDefault("name","Teacher")));notice.put("sourceType","meeting");notice.put("meetingId",ref.getId());notice.put("createdAt",com.google.firebase.Timestamp.now());firestore.collection("notices").add(notice);try{JSONObject x=new JSONObject();x.put("success",true);JSONObject item=new JSONObject();item.put("id",ref.getId());for(String k:m.keySet())item.put(k,m.get(k) instanceof com.google.firebase.Timestamp?((com.google.firebase.Timestamp)m.get(k)).toDate().toString():m.get(k));x.put("meeting",item);respond(cb,x.toString());}catch(Exception e){respond(cb,error("Class saved but could not prepare response."));}}).addOnFailureListener(e->respond(cb,error(message(e))));}).addOnFailureListener(e->respond(cb,error(message(e))));}).addOnFailureListener(e->respond(cb,error(message(e))));}
        @JavascriptInterface public void listMeetings(String cb){com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(d->{Map<String,Object> p=d.getData();if(p==null||!Boolean.TRUE.equals(p.get("approved"))||!"approved".equals(p.get("status"))){respond(cb,error("Approved account required."));return;}if("admin".equals(p.get("role"))){firestore.collection("meetings").get().addOnSuccessListener(s->sendLearningItems(cb,s)).addOnFailureListener(e->respond(cb,error(message(e))));}else{java.util.List<String> ids=(java.util.List<String>)p.get("batchIds");fetchLearningItems(cb,"meetings",ids==null?new java.util.ArrayList<>():ids,0,new org.json.JSONArray());}}).addOnFailureListener(e->respond(cb,error(message(e))));}
        @JavascriptInterface public void endMeeting(String id,String cb){com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(d->{Map<String,Object> p=d.getData();firestore.collection("meetings").document(id).get().addOnSuccessListener(m->{if(!m.exists()){respond(cb,error("Class not found."));return;}if(!"admin".equals(p.get("role"))&&!u.getUid().equals(m.getString("teacherId"))){respond(cb,error("Only the class teacher or admin can end it."));return;}m.getReference().update("status","ended").addOnSuccessListener(v->respond(cb,success("Class ended."))).addOnFailureListener(e->respond(cb,error(message(e))));}).addOnFailureListener(e->respond(cb,error(message(e))));}).addOnFailureListener(e->respond(cb,error(message(e))));}
        private void saveLearningDocument(String collection, Map<String,Object> data, String cb) {
            firestore.collection(collection).add(data)
                .addOnSuccessListener(ref->{try{JSONObject out=new JSONObject();out.put("success",true);out.put("id",ref.getId());respond(cb,out.toString());}
                catch(Exception e){respond(cb,error("Saved, but response formatting failed."));}})
                .addOnFailureListener(e->respond(cb,error(message(e))));
        }
        private void uploadLearningFiles(String collection,String batchId,org.json.JSONArray files,int index,
                java.util.List<Map<String,Object>> uploaded,Map<String,Object> data,String cb) {
            if(files==null||index>=files.length()){data.put("files",uploaded);saveLearningDocument(collection,data,cb);return;}
            try {
                JSONObject file=files.getJSONObject(index);
                String name=file.optString("name","attachment"),mime=file.optString("type","application/octet-stream");
                String dataUrl=file.optString("data","");
                int comma=dataUrl.indexOf(',');
                if(comma<0){respond(cb,error("Invalid attachment data for "+name));return;}
                byte[] bytes=Base64.decode(dataUrl.substring(comma+1),Base64.DEFAULT);
                if(bytes.length>10*1024*1024){respond(cb,error(name+" exceeds the 10 MB attachment limit."));return;}
                String safeName=name.replaceAll("[^A-Za-z0-9._-]","_");
                String storagePath="learningFiles/"+batchId+"/"+collection+"/"+java.util.UUID.randomUUID().toString()+"_"+safeName;
                StorageReference ref=FirebaseStorage.getInstance().getReference().child(storagePath);
                com.google.firebase.storage.StorageMetadata metadata=new com.google.firebase.storage.StorageMetadata.Builder()
                    .setContentType(mime.isEmpty()?"application/octet-stream":mime).build();
                ref.putBytes(bytes,metadata).addOnSuccessListener(task->ref.getDownloadUrl().addOnSuccessListener(uri->{
                    Map<String,Object> item=new HashMap<>();item.put("name",name);item.put("type",mime);
                    item.put("url",uri.toString());item.put("storagePath",storagePath);
                    uploaded.add(item);uploadLearningFiles(collection,batchId,files,index+1,uploaded,data,cb);
                }).addOnFailureListener(e->respond(cb,error(message(e))))).addOnFailureListener(e->respond(cb,error(message(e))));
            } catch(Exception e){respond(cb,error("Could not process attachment."));}
        }
        @JavascriptInterface public void publishLearningItem(String type,String payload,String cb) {
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();
            if(u==null){respond(cb,error("Sign in again."));return;}
            String collection="homework".equals(type)?"assignments":type;
            if(!java.util.Arrays.asList("assignments","tests","notices","materials","recordings").contains(collection)){respond(cb,error("Unsupported content type."));return;}
            try {
                JSONObject input=new JSONObject(payload);String batchId=input.optString("batchId","");
                if(batchId.isEmpty()){respond(cb,error("Select a batch."));return;}
                firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(ud->{
                    Map<String,Object> p=ud.getData();
                    if(p==null||!Boolean.TRUE.equals(p.get("approved"))||!"approved".equals(p.get("status"))){respond(cb,error("Approved account required."));return;}
                    String role=String.valueOf(p.get("role"));
                    if(!"admin".equals(role)&&!"teacher".equals(role)){respond(cb,error("Only staff can publish."));return;}
                    firestore.collection("batches").document(batchId).get().addOnSuccessListener(bd->{
                        java.util.List<String> tids=(java.util.List<String>)bd.get("teacherIds");
                        if(!bd.exists()||(!"admin".equals(role)&&(tids==null||!tids.contains(u.getUid())))){respond(cb,error("You are not assigned to this batch."));return;}
                        try {
                            Map<String,Object> data=new HashMap<>();java.util.Iterator<String> it=input.keys();
                            while(it.hasNext()){
                                String k=it.next();if("files".equals(k))continue;
                                Object v=input.get(k);
                                if(v instanceof org.json.JSONArray){org.json.JSONArray ar=(org.json.JSONArray)v;java.util.List<Object> list=new java.util.ArrayList<>();
                                    for(int i=0;i<ar.length();i++){Object q=ar.get(i);list.add(q instanceof JSONObject?jsonMap((JSONObject)q):q);}v=list;}
                                data.put(k,v);
                            }
                            data.put("batchId",batchId);data.put("createdBy",u.getUid());
                            data.put("by",String.valueOf(p.getOrDefault("name","Teacher")));
                            data.put("createdAt",com.google.firebase.Timestamp.now());
                            uploadLearningFiles(collection,batchId,input.optJSONArray("files"),0,new java.util.ArrayList<>(),data,cb);
                        } catch(Exception e){respond(cb,error("Invalid content."));}
                    }).addOnFailureListener(e->respond(cb,error(message(e))));
                }).addOnFailureListener(e->respond(cb,error(message(e))));
            } catch(Exception e){respond(cb,error("Invalid content data."));}
        }
        @JavascriptInterface public void listLearningItems(String type,String cb){com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}String collection="homework".equals(type)?"assignments":type;if(!java.util.Arrays.asList("assignments","tests","notices","materials","recordings").contains(collection)){respond(cb,error("Unsupported content type."));return;}firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(d->{Map<String,Object> p=d.getData();if(p==null||!Boolean.TRUE.equals(p.get("approved"))||!"approved".equals(p.get("status"))){respond(cb,error("Approved account required."));return;}if("admin".equals(p.get("role"))){firestore.collection(collection).get().addOnSuccessListener(s->sendLearningItems(cb,s)).addOnFailureListener(e->respond(cb,error(message(e))));}else{java.util.List<String> ids=(java.util.List<String>)p.get("batchIds");fetchLearningItems(cb,collection,ids==null?new java.util.ArrayList<>():ids,0,new org.json.JSONArray());}}).addOnFailureListener(e->respond(cb,error(message(e))));}
        private void fetchLearningItems(String cb,String collection,java.util.List<String> ids,int i,org.json.JSONArray a){if(i>=ids.size()){try{JSONObject o=new JSONObject();o.put("success",true);o.put("items",a);respond(cb,o.toString());}catch(Exception e){respond(cb,error("Could not format items."));}return;}firestore.collection(collection).whereEqualTo("batchId",ids.get(i)).get().addOnSuccessListener(s->{appendItems(a,s);fetchLearningItems(cb,collection,ids,i+1,a);}).addOnFailureListener(e->respond(cb,error(message(e))));}
        private void appendItems(org.json.JSONArray a,com.google.firebase.firestore.QuerySnapshot s){for(com.google.firebase.firestore.QueryDocumentSnapshot d:s){try{JSONObject x=new JSONObject();x.put("id",d.getId());for(String k:d.getData().keySet()){Object v=d.get(k);if(v instanceof com.google.firebase.Timestamp)v=((com.google.firebase.Timestamp)v).toDate().toString();else if(v instanceof java.util.List)v=new org.json.JSONArray((java.util.Collection<?>)v);else if(v instanceof Map)v=new JSONObject((Map<?,?>)v);x.put(k,v==null?JSONObject.NULL:v);}a.put(x);}catch(Exception ignored){}}}
        private void sendLearningItems(String cb,com.google.firebase.firestore.QuerySnapshot s){org.json.JSONArray a=new org.json.JSONArray();appendItems(a,s);try{JSONObject o=new JSONObject();o.put("success",true);o.put("items",a);respond(cb,o.toString());}catch(Exception e){respond(cb,error("Could not format items."));}}
        private Map<String,Object> jsonMap(JSONObject object) throws Exception {Map<String,Object> out=new HashMap<>();java.util.Iterator<String> keys=object.keys();while(keys.hasNext()){String key=keys.next();Object value=object.get(key);if(value instanceof JSONObject)value=jsonMap((JSONObject)value);else if(value instanceof org.json.JSONArray){org.json.JSONArray array=(org.json.JSONArray)value;java.util.List<Object> list=new java.util.ArrayList<>();for(int i=0;i<array.length();i++){Object item=array.get(i);list.add(item instanceof JSONObject?jsonMap((JSONObject)item):item);}value=list;}if(value==JSONObject.NULL)value=null;out.put(key,value);}return out;}

        @JavascriptInterface public void listBatchStudents(String batchId,String cb) {
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();
            if(u==null){respond(cb,error("Sign in again."));return;}
            firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(meDoc->{
                Map<String,Object> p=meDoc.getData(); String role=p==null?"":String.valueOf(p.get("role"));
                if(p==null||!Boolean.TRUE.equals(p.get("approved"))||!"approved".equals(p.get("status"))){respond(cb,error("Approved account required."));return;}
                firestore.collection("batches").document(batchId).get().addOnSuccessListener(b->{
                    if(!b.exists()){respond(cb,error("Batch not found."));return;}
                    java.util.List<String> ids=(java.util.List<String>)b.get("studentIds");
                    java.util.List<String> tids=(java.util.List<String>)b.get("teacherIds");
                    if(!"admin".equals(role)&&( !"teacher".equals(role)||tids==null||!tids.contains(u.getUid()))){respond(cb,error("You are not assigned to this batch."));return;}
                    if(ids==null)ids=new java.util.ArrayList<>();
                    listBatchStudentDocs(cb,ids,0,new org.json.JSONArray());
                }).addOnFailureListener(e->respond(cb,error(message(e))));
            }).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        private void listBatchStudentDocs(String cb,java.util.List<String> ids,int i,org.json.JSONArray arr){
            if(i>=ids.size()){try{JSONObject o=new JSONObject();o.put("success",true);o.put("users",arr);respond(cb,o.toString());}catch(Exception e){respond(cb,error("Could not format students."));}return;}
            firestore.collection("users").document(ids.get(i)).get().addOnSuccessListener(d->{if(d.exists()&&"student".equals(d.getString("role")))try{JSONObject x=new JSONObject();x.put("uid",d.getId());x.put("name",d.getString("name"));arr.put(x);}catch(Exception ignored){}listBatchStudentDocs(cb,ids,i+1,arr);}).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        private boolean staffCanAccessBatch(String uid,Map<String,Object> p,String batchId){if(p==null)return false;if("admin".equals(p.get("role")))return true;if(!"teacher".equals(p.get("role")))return false;return true;}
        @JavascriptInterface public void getAttendance(String batchId,String date,String cb){
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}
            firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(ud->{Map<String,Object> p=ud.getData();if(p==null||!Boolean.TRUE.equals(p.get("approved"))||!"approved".equals(p.get("status"))){respond(cb,error("Approved account required."));return;}
                firestore.collection("batches").document(batchId).get().addOnSuccessListener(b->{java.util.List<String> tids=(java.util.List<String>)b.get("teacherIds");
                    if(!"admin".equals(p.get("role"))&&(!"teacher".equals(p.get("role"))||tids==null||!tids.contains(u.getUid()))){respond(cb,error("Only Admin or the assigned Teacher can view batch attendance."));return;}
                    com.google.firebase.firestore.DocumentReference session=firestore.collection("attendance").document(batchId+"_"+date);
                    session.collection("students").get().addOnSuccessListener(s->{try{JSONObject records=new JSONObject();for(com.google.firebase.firestore.DocumentSnapshot d:s.getDocuments()){String sid=d.getString("studentId"),status=d.getString("status");if(sid!=null&&status!=null)records.put(sid,status);}if(s.isEmpty()){session.get().addOnSuccessListener(legacy->{try{Map<String,Object> old=legacy.exists()?(Map<String,Object>)legacy.get("records"):null;if(old!=null)for(String sid:old.keySet())records.put(sid,String.valueOf(old.get(sid)));JSONObject out=new JSONObject();out.put("success",true);out.put("records",records);respond(cb,out.toString());}catch(Exception e){respond(cb,error("Could not format legacy attendance."));}}).addOnFailureListener(e->respond(cb,error(message(e))));return;}JSONObject out=new JSONObject();out.put("success",true);out.put("records",records);respond(cb,out.toString());}catch(Exception e){respond(cb,error("Could not format attendance."));}}).addOnFailureListener(e->respond(cb,error(message(e))));
                }).addOnFailureListener(e->respond(cb,error(message(e))));
            }).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        @JavascriptInterface public void getMyAttendance(String cb){
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}
            firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(ud->{Map<String,Object> p=ud.getData();if(p==null||!Boolean.TRUE.equals(p.get("approved"))||!"approved".equals(p.get("status"))||!"student".equals(p.get("role"))){respond(cb,error("Approved student account required."));return;}
                firestore.collection("users").document(u.getUid()).collection("attendance").get().addOnSuccessListener(s->{try{org.json.JSONArray items=new org.json.JSONArray();for(com.google.firebase.firestore.DocumentSnapshot d:s.getDocuments()){JSONObject item=new JSONObject();item.put("batchId",d.getString("batchId"));item.put("date",d.getString("date"));item.put("status",d.getString("status"));items.put(item);}JSONObject out=new JSONObject();out.put("success",true);out.put("items",items);respond(cb,out.toString());}catch(Exception e){respond(cb,error("Could not format your attendance history."));}}).addOnFailureListener(e->respond(cb,error(message(e))));
            }).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        @JavascriptInterface public void setAttendance(String batchId,String date,String studentUid,String status,String cb){
            if(!"Present".equals(status)&&!"Absent".equals(status)&&!status.isEmpty()){respond(cb,error("Invalid attendance status."));return;}
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}
            firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(ud->{Map<String,Object> p=ud.getData();if(p==null||!Boolean.TRUE.equals(p.get("approved"))||!"approved".equals(p.get("status"))){respond(cb,error("Approved account required."));return;}
                firestore.collection("batches").document(batchId).get().addOnSuccessListener(b->{java.util.List<String> tids=(java.util.List<String>)b.get("teacherIds"),sids=(java.util.List<String>)b.get("studentIds");
                    if(!"admin".equals(p.get("role"))&&(!"teacher".equals(p.get("role"))||tids==null||!tids.contains(u.getUid()))){respond(cb,error("Only Admin or the assigned Teacher can mark attendance."));return;}
                    if(sids==null||!sids.contains(studentUid)){respond(cb,error("Student is not assigned to this batch."));return;}
                    com.google.firebase.firestore.DocumentReference ref=firestore.collection("attendance").document(batchId+"_"+date).collection("students").document(studentUid);
                    com.google.firebase.firestore.DocumentReference personal=firestore.collection("users").document(studentUid).collection("attendance").document(batchId+"_"+date);
                    if(status.isEmpty()){com.google.firebase.firestore.WriteBatch writes=firestore.batch();writes.delete(ref);writes.delete(personal);writes.commit().addOnSuccessListener(v->respond(cb,success("Attendance mark cleared."))).addOnFailureListener(e->respond(cb,error(message(e))));return;}
                    Map<String,Object> data=new HashMap<>();data.put("batchId",batchId);data.put("date",date);data.put("studentId",studentUid);data.put("status",status);data.put("markedBy",u.getUid());data.put("updatedAt",com.google.firebase.Timestamp.now());
                    com.google.firebase.firestore.WriteBatch writes=firestore.batch();writes.set(ref,data);writes.set(personal,data);writes.commit().addOnSuccessListener(v->respond(cb,success("Attendance saved to Firebase."))).addOnFailureListener(e->respond(cb,error(message(e))));
                }).addOnFailureListener(e->respond(cb,error(message(e))));
            }).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        @JavascriptInterface public void listSubmissions(String cb){
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}
            firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(d->{Map<String,Object> p=d.getData();if(p==null||!Boolean.TRUE.equals(p.get("approved"))||!"approved".equals(p.get("status"))){respond(cb,error("Approved account required."));return;}
                com.google.firebase.firestore.Query q;
                if("admin".equals(p.get("role")))q=firestore.collection("submissions");
                else if("teacher".equals(p.get("role"))){java.util.List<String> ids=(java.util.List<String>)p.get("batchIds");fetchLearningItems(cb,"submissions",ids==null?new java.util.ArrayList<>():ids,0,new org.json.JSONArray());return;}
                else q=firestore.collection("submissions").whereEqualTo("studentId",u.getUid());
                q.get().addOnSuccessListener(s->sendLearningItems(cb,s)).addOnFailureListener(e->respond(cb,error(message(e))));
            }).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        @JavascriptInterface public void submitHomework(String assignmentId,String batchId,String answer,String cb){
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}
            firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(d->{Map<String,Object> p=d.getData();java.util.List<String> ids=p==null?null:(java.util.List<String>)p.get("batchIds");if(p==null||!"student".equals(p.get("role"))||!Boolean.TRUE.equals(p.get("approved"))||!"approved".equals(p.get("status"))||ids==null||!ids.contains(batchId)){respond(cb,error("You are not approved for this batch."));return;}
                firestore.collection("assignments").document(assignmentId).get().addOnSuccessListener(a->{if(!a.exists()||!batchId.equals(a.getString("batchId"))){respond(cb,error("Homework not found for this batch."));return;}
                    Map<String,Object> data=new HashMap<>();data.put("assignmentId",assignmentId);data.put("assignmentTitle",a.getString("title"));data.put("batchId",batchId);data.put("studentId",u.getUid());data.put("studentName",String.valueOf(p.getOrDefault("name","Student")));data.put("text",answer.trim());data.put("updatedAt",com.google.firebase.Timestamp.now());
                    firestore.collection("submissions").document(assignmentId+"_"+u.getUid()).set(data).addOnSuccessListener(v->respond(cb,success("Homework submitted to Firebase."))).addOnFailureListener(e->respond(cb,error(message(e))));
                }).addOnFailureListener(e->respond(cb,error(message(e))));
            }).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        private void checkBatchContentBeforeDelete(String batchId,String cb,int index,String[] collections) {
            if(index>=collections.length){
                firestore.collection("batches").document(batchId).delete()
                    .addOnSuccessListener(v->respond(cb,success("Empty batch deleted from Firebase.")))
                    .addOnFailureListener(e->respond(cb,error(message(e))));
                return;
            }
            firestore.collection(collections[index]).whereEqualTo("batchId",batchId).limit(1).get()
                .addOnSuccessListener(snapshot->{
                    if(!snapshot.isEmpty()){respond(cb,error("This batch still has "+collections[index]+" data. Deletion is blocked to preserve this history."));return;}
                    checkBatchContentBeforeDelete(batchId,cb,index+1,collections);
                }).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        @JavascriptInterface public void deleteBatch(String batchId,String cb){
            requireAdmin(cb,adminData->firestore.collection("batches").document(batchId).get().addOnSuccessListener(b->{
                if(!b.exists()){respond(cb,error("Batch not found."));return;}
                java.util.List<String> teachers=(java.util.List<String>)b.get("teacherIds");
                java.util.List<String> students=(java.util.List<String>)b.get("studentIds");
                if((teachers!=null&&!teachers.isEmpty())||(students!=null&&!students.isEmpty())){
                    respond(cb,error("Remove all teacher and student assignments before deleting this batch."));return;
                }
                String[] collections={"assignments","tests","notices","materials","classes","meetings","recordings","attendance","submissions","roomChats","roomBoards","roomAttachments"};
                checkBatchContentBeforeDelete(batchId,cb,0,collections);
            }).addOnFailureListener(e->respond(cb,error(message(e)))));
        }
        @JavascriptInterface public void changePassword(String oldPassword,String newPassword,String cb){
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}if(newPassword==null||newPassword.length()<6){respond(cb,error("New password must be at least 6 characters."));return;}
            com.google.firebase.auth.AuthCredential credential=com.google.firebase.auth.EmailAuthProvider.getCredential(u.getEmail(),oldPassword);
            u.reauthenticate(credential).addOnSuccessListener(v->u.updatePassword(newPassword).addOnSuccessListener(done->respond(cb,success("Firebase password updated."))).addOnFailureListener(e->respond(cb,error(message(e))))).addOnFailureListener(e->respond(cb,error("Current password is incorrect or sign-in expired.")));
        }


        private void withMeetingAccess(String meetingId, boolean staffOnly, String cb, MeetingAction action) {
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();
            if(u==null){respond(cb,error("Sign in again."));return;}
            firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(userDoc->{
                Map<String,Object> p=userDoc.getData();
                if(p==null||!Boolean.TRUE.equals(p.get("approved"))||!"approved".equals(p.get("status"))){respond(cb,error("Approved account required."));return;}
                firestore.collection("meetings").document(meetingId).get().addOnSuccessListener(meeting->{
                    if(!meeting.exists()){respond(cb,error("Meeting not found."));return;}
                    String batchId=meeting.getString("batchId"), role=String.valueOf(p.get("role"));
                    java.util.List<String> ids=(java.util.List<String>)p.get("batchIds");
                    boolean admin="admin".equals(role);
                    boolean teacher="teacher".equals(role)&&u.getUid().equals(meeting.getString("teacherId"));
                    boolean member=ids!=null&&ids.contains(batchId);
                    if(!admin&&!teacher&&!member){respond(cb,error("You are not a member of this class."));return;}
                    if(staffOnly&&!admin&&!teacher){respond(cb,error("Only the assigned teacher or admin can do this."));return;}
                    com.google.firebase.Timestamp starts=meeting.getTimestamp("startAt"),expires=meeting.getTimestamp("expiresAt");
                    if(starts==null||expires==null||com.google.firebase.Timestamp.now().compareTo(starts)<0){respond(cb,error("This class has not started yet."));return;}
                    if(com.google.firebase.Timestamp.now().compareTo(expires)>=0||"ended".equals(meeting.getString("status"))){respond(cb,error("Meeting Expired — the 60-minute access window has closed."));return;}
                    action.run(meeting,p);
                }).addOnFailureListener(e->respond(cb,error(message(e))));
            }).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        @JavascriptInterface public void validateMeetingAccess(String meetingId,String cb) {
            withMeetingAccess(meetingId,false,cb,(meeting,p)->respond(cb,success("Meeting access verified.")));
        }
        @JavascriptInterface public void sendRoomMessage(String meetingId,String messageText,String cb) {
            String clean=messageText==null?"":messageText.trim();
            if(clean.isEmpty()||clean.length()>2000){respond(cb,error("Message must be between 1 and 2000 characters."));return;}
            withMeetingAccess(meetingId,false,cb,(meeting,p)->{
                com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();
                Map<String,Object> data=new HashMap<>();
                data.put("meetingId",meetingId);data.put("batchId",meeting.getString("batchId"));
                data.put("uid",u.getUid());data.put("name",String.valueOf(p.getOrDefault("name","User")));
                data.put("text",clean);data.put("createdAt",FieldValue.serverTimestamp());
                firestore.collection("roomChats").add(data).addOnSuccessListener(ref->respond(cb,success("Message sent."))).addOnFailureListener(e->respond(cb,error(message(e))));
            });
        }
        @JavascriptInterface public void listRoomMessages(String meetingId,String cb) {
            withMeetingAccess(meetingId,false,cb,(meeting,p)->firestore.collection("roomChats").whereEqualTo("meetingId",meetingId).whereEqualTo("batchId",meeting.getString("batchId")).get()
                .addOnSuccessListener(s->sendLearningItems(cb,s)).addOnFailureListener(e->respond(cb,error(message(e)))));
        }
        @JavascriptInterface public void startRoomChatListener(String meetingId,String cb) {
            withMeetingAccess(meetingId,false,cb,(meeting,p)->{
                ListenerRegistration old=roomChatListeners.remove(meetingId);
                if(old!=null)old.remove();
                ListenerRegistration registration=firestore.collection("roomChats")
                    .whereEqualTo("meetingId",meetingId)
                    .whereEqualTo("batchId",meeting.getString("batchId"))
                    .addSnapshotListener((snapshot,e)->{
                        if(e!=null){pushRoomChatUpdate(meetingId,error(message(e)));return;}
                        if(snapshot==null)return;
                        org.json.JSONArray items=new org.json.JSONArray();
                        appendItems(items,snapshot);
                        try{JSONObject out=new JSONObject();out.put("success",true);out.put("items",items);pushRoomChatUpdate(meetingId,out.toString());}
                        catch(Exception ignored){}
                    });
                roomChatListeners.put(meetingId,registration);
                respond(cb,success("Live classroom chat connected."));
            });
        }
        @JavascriptInterface public void stopRoomChatListener(String meetingId) {
            ListenerRegistration old=roomChatListeners.remove(meetingId);
            if(old!=null)old.remove();
        }
        private void pushRoomChatUpdate(String meetingId,String payload) {
            runOnUiThread(()->{if(webView!=null)webView.evaluateJavascript(
                "window.onRoomChatUpdate&&window.onRoomChatUpdate("+JSONObject.quote(meetingId)+","+JSONObject.quote(payload)+")",null);});
        }
        @JavascriptInterface public void saveRoomBoard(String meetingId,String dataUrl,String cb) {
            withMeetingAccess(meetingId,true,cb,(meeting,p)->{
                String batchId=meeting.getString("batchId");
                if(dataUrl==null||dataUrl.isEmpty()){
                    Map<String,Object> blank=new HashMap<>();blank.put("meetingId",meetingId);blank.put("batchId",batchId);
                    blank.put("updatedBy",auth.getCurrentUser().getUid());blank.put("downloadUrl","");blank.put("updatedAt",FieldValue.serverTimestamp());
                    firestore.collection("roomBoards").document(meetingId).set(blank).addOnSuccessListener(v->respond(cb,success("Whiteboard cleared."))).addOnFailureListener(e->respond(cb,error(message(e))));
                    return;
                }
                try{
                    int comma=dataUrl.indexOf(',');
                    byte[] bytes=Base64.decode(comma>=0?dataUrl.substring(comma+1):dataUrl,Base64.DEFAULT);
                    if(bytes.length>5*1024*1024){respond(cb,error("Whiteboard image is too large."));return;}
                    StorageReference ref=FirebaseStorage.getInstance().getReference().child("roomBoards/"+batchId+"/"+meetingId+"/board.jpg");
                    ref.putBytes(bytes,new com.google.firebase.storage.StorageMetadata.Builder().setContentType("image/jpeg").build()).addOnSuccessListener(task->ref.getDownloadUrl().addOnSuccessListener(uri->{
                        Map<String,Object> board=new HashMap<>();board.put("meetingId",meetingId);board.put("batchId",batchId);
                        board.put("updatedBy",auth.getCurrentUser().getUid());board.put("downloadUrl",uri.toString());board.put("updatedAt",FieldValue.serverTimestamp());
                        firestore.collection("roomBoards").document(meetingId).set(board).addOnSuccessListener(v->respond(cb,success("Whiteboard synced."))).addOnFailureListener(e->respond(cb,error(message(e))));
                    }).addOnFailureListener(e->respond(cb,error(message(e))))).addOnFailureListener(e->respond(cb,error(message(e))));
                }catch(Exception e){respond(cb,error("Could not process whiteboard image."));}
            });
        }
        @JavascriptInterface public void getRoomBoard(String meetingId,String cb) {
            withMeetingAccess(meetingId,false,cb,(meeting,p)->firestore.collection("roomBoards").document(meetingId).get().addOnSuccessListener(d->{
                try{JSONObject out=new JSONObject();out.put("success",true);out.put("downloadUrl",d.exists()?String.valueOf(d.get("downloadUrl")==null?"":d.get("downloadUrl")):"");respond(cb,out.toString());}
                catch(Exception e){respond(cb,error("Could not read whiteboard."));}
            }).addOnFailureListener(e->respond(cb,error(message(e)))));
        }
        @JavascriptInterface public void uploadRoomFile(String meetingId,String fileName,String mimeType,String dataUrl,String cb) {
            withMeetingAccess(meetingId,true,cb,(meeting,p)->{
                try{
                    int comma=dataUrl==null?-1:dataUrl.indexOf(',');
                    if(comma<0){respond(cb,error("Invalid file data."));return;}
                    byte[] bytes=Base64.decode(dataUrl.substring(comma+1),Base64.DEFAULT);
                    if(bytes.length>10*1024*1024){respond(cb,error("Each class attachment must be 10 MB or smaller."));return;}
                    String batchId=meeting.getString("batchId");
                    String safeName=(fileName==null?"file":fileName).replaceAll("[^A-Za-z0-9._-]","_");
                    String storagePath="roomAttachments/"+batchId+"/"+meetingId+"/"+java.util.UUID.randomUUID().toString()+"_"+safeName;
                    StorageReference ref=FirebaseStorage.getInstance().getReference().child(storagePath);
                    com.google.firebase.storage.StorageMetadata metadata=new com.google.firebase.storage.StorageMetadata.Builder()
                        .setContentType(mimeType==null||mimeType.isEmpty()?"application/octet-stream":mimeType).build();
                    ref.putBytes(bytes,metadata).addOnSuccessListener(task->ref.getDownloadUrl().addOnSuccessListener(uri->{
                        com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();
                        Map<String,Object> item=new HashMap<>();item.put("meetingId",meetingId);item.put("batchId",batchId);
                        item.put("name",fileName==null?"Attachment":fileName);item.put("contentType",mimeType==null?"":mimeType);
                        item.put("downloadUrl",uri.toString());item.put("storagePath",storagePath);item.put("uploadedBy",u.getUid());
                        item.put("by",String.valueOf(p.getOrDefault("name","Teacher")));item.put("createdAt",FieldValue.serverTimestamp());
                        firestore.collection("roomAttachments").add(item).addOnSuccessListener(doc->respond(cb,success("Attachment uploaded to Firebase Storage."))).addOnFailureListener(e->respond(cb,error(message(e))));
                    }).addOnFailureListener(e->respond(cb,error(message(e))))).addOnFailureListener(e->respond(cb,error(message(e))));
                }catch(Exception e){respond(cb,error("Could not upload attachment."));}
            });
        }
        @JavascriptInterface public void listRoomFiles(String meetingId,String cb) {
            withMeetingAccess(meetingId,false,cb,(meeting,p)->firestore.collection("roomAttachments").whereEqualTo("meetingId",meetingId).whereEqualTo("batchId",meeting.getString("batchId")).get()
                .addOnSuccessListener(s->sendLearningItems(cb,s)).addOnFailureListener(e->respond(cb,error(message(e)))));
        }

        private boolean canAccessBatchChat(Map<String,Object> profile,String batchId,String uid) {
            if(profile==null||!Boolean.TRUE.equals(profile.get("approved"))||!"approved".equals(profile.get("status")))return false;
            String role=String.valueOf(profile.get("role"));
            if("admin".equals(role))return true;
            java.util.List<String> ids=(java.util.List<String>)profile.get("batchIds");
            if(ids!=null&&ids.contains(batchId))return true;
            // Firestore and Storage rules perform the authoritative teacherIds check.
            return "teacher".equals(role);
        }
        @JavascriptInterface public void sendBatchChatMessage(String batchId,String messageText,String cb) {
            String clean=messageText==null?"":messageText.trim();
            if(batchId==null||batchId.isEmpty()||clean.isEmpty()||clean.length()>2000){respond(cb,error("Choose a batch and enter a message of up to 2000 characters."));return;}
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}
            firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(doc->{
                Map<String,Object> p=doc.getData();if(!canAccessBatchChat(p,batchId,u.getUid())){respond(cb,error("You are not an approved member of this batch."));return;}
                Map<String,Object> data=new HashMap<>();data.put("batchId",batchId);data.put("uid",u.getUid());data.put("name",String.valueOf(p.getOrDefault("name","Member")));data.put("text",clean);data.put("createdAt",FieldValue.serverTimestamp());
                firestore.collection("batchChats").add(data).addOnSuccessListener(ref->respond(cb,success("Message sent."))).addOnFailureListener(e->respond(cb,error(message(e))));
            }).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        private String presenceDocId(String batchId,String uid){return batchId+"_"+uid;}
        private void writeBatchPresence(String batchId,boolean online){
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null)return;
            firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(doc->{
                Map<String,Object> p=doc.getData();if(!canAccessBatchChat(p,batchId,u.getUid()))return;
                Map<String,Object> data=new HashMap<>();data.put("batchId",batchId);data.put("uid",u.getUid());data.put("name",String.valueOf(p.getOrDefault("name","Member")));data.put("online",online);data.put("lastSeen",FieldValue.serverTimestamp());
                firestore.collection("batchPresence").document(presenceDocId(batchId,u.getUid())).set(data);
            });
        }
        @JavascriptInterface public void updateBatchPresence(String batchId,String cb){
            if(batchId==null||batchId.isEmpty()){respond(cb,error("Select a batch."));return;}
            writeBatchPresence(batchId,true);respond(cb,success("Presence updated."));
        }
        private void pushBatchPresenceUpdate(String batchId,String payload){
            runOnUiThread(()->{if(webView!=null)webView.evaluateJavascript("window.onBatchPresenceUpdate&&window.onBatchPresenceUpdate("+JSONObject.quote(batchId)+","+JSONObject.quote(payload)+")",null);});
        }
        @JavascriptInterface public void sendBatchChatAttachment(String batchId,String fileName,String mimeType,String base64,String messageText,String cb){
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();
            if(u==null){respond(cb,error("Sign in again."));return;}
            if(batchId==null||fileName==null||base64==null||base64.length()>14*1024*1024){respond(cb,error("Invalid attachment."));return;}
            if(!("image/jpeg".equals(mimeType)||"image/png".equals(mimeType)||"image/webp".equals(mimeType)||"application/pdf".equals(mimeType))){respond(cb,error("Only JPG, PNG, WEBP or PDF files are allowed."));return;}
            firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(doc->{
                Map<String,Object> p=doc.getData();if(!canAccessBatchChat(p,batchId,u.getUid())){respond(cb,error("You are not an approved member of this batch."));return;}
                try{
                    byte[] bytes=Base64.decode(base64,Base64.DEFAULT);if(bytes.length==0||bytes.length>10*1024*1024){respond(cb,error("Attachment must be under 10 MB."));return;}
                    String safeName=fileName.replaceAll("[^A-Za-z0-9._-]","_");String objectName=java.util.UUID.randomUUID().toString()+"_"+safeName;
                    StorageReference ref=FirebaseStorage.getInstance().getReference().child("batchChats/"+batchId+"/"+u.getUid()+"/"+objectName);
                    StorageMetadata metadata=new StorageMetadata.Builder().setContentType(mimeType).build();
                    ref.putBytes(bytes,metadata).addOnSuccessListener(task->{
                        Map<String,Object> data=new HashMap<>();data.put("batchId",batchId);data.put("uid",u.getUid());data.put("name",String.valueOf(p.getOrDefault("name","Member")));data.put("text",messageText==null?"":messageText.trim());data.put("fileName",safeName);data.put("fileType",mimeType);data.put("storagePath",ref.getPath());data.put("fileSize",bytes.length);data.put("createdAt",FieldValue.serverTimestamp());
                        firestore.collection("batchChats").add(data).addOnSuccessListener(refDoc->respond(cb,success("Attachment sent."))).addOnFailureListener(e->respond(cb,error(message(e))));
                    }).addOnFailureListener(e->respond(cb,error(message(e))));
                }catch(Exception e){respond(cb,error("Could not process attachment."));}
            }).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        @JavascriptInterface public void downloadBatchChatAttachment(String batchId,String storagePath,String cb){
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}
            if(batchId==null||storagePath==null||!storagePath.startsWith("batchChats/"+batchId+"/")){respond(cb,error("Invalid attachment path."));return;}
            firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(doc->{
                if(!canAccessBatchChat(doc.getData(),batchId,u.getUid())){respond(cb,error("You are not a member of this batch."));return;}
                FirebaseStorage.getInstance().getReference().child(storagePath).getBytes(10L*1024*1024).addOnSuccessListener(bytes->{
                    try{JSONObject out=new JSONObject();out.put("success",true);out.put("base64",Base64.encodeToString(bytes,Base64.NO_WRAP));respond(cb,out.toString());}
                    catch(Exception e){respond(cb,error("Could not prepare the attachment."));}
                }).addOnFailureListener(e->respond(cb,error(message(e))));
            }).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        @JavascriptInterface public void startBatchChatListener(String batchId,String cb) {
            com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser();if(u==null){respond(cb,error("Sign in again."));return;}
            firestore.collection("users").document(u.getUid()).get().addOnSuccessListener(doc->{
                Map<String,Object> p=doc.getData();if(!canAccessBatchChat(p,batchId,u.getUid())){respond(cb,error("You are not an approved member of this batch."));return;}
                ListenerRegistration old=batchChatListeners.remove(batchId);if(old!=null)old.remove();
                ListenerRegistration listener=firestore.collection("batchChats").whereEqualTo("batchId",batchId).addSnapshotListener((snapshot,e)->{
                    if(e!=null){pushBatchChatUpdate(batchId,error(message(e)));return;}
                    if(snapshot==null)return;org.json.JSONArray items=new org.json.JSONArray();appendItems(items,snapshot);
                    try{JSONObject out=new JSONObject();out.put("success",true);out.put("items",items);pushBatchChatUpdate(batchId,out.toString());}catch(Exception ignored){}
                });
                batchChatListeners.put(batchId,listener);
                writeBatchPresence(batchId,true);
                ListenerRegistration oldPresence=batchPresenceListeners.remove(batchId);if(oldPresence!=null)oldPresence.remove();
                ListenerRegistration presence=firestore.collection("batchPresence").whereEqualTo("batchId",batchId).addSnapshotListener((presenceSnap,presenceError)->{
                    if(presenceError!=null){pushBatchPresenceUpdate(batchId,error(message(presenceError)));return;}
                    if(presenceSnap==null)return;org.json.JSONArray presenceItems=new org.json.JSONArray();
                    for(com.google.firebase.firestore.QueryDocumentSnapshot pd:presenceSnap){try{JSONObject item=new JSONObject();item.put("uid",pd.getString("uid"));item.put("name",pd.getString("name"));item.put("online",Boolean.TRUE.equals(pd.getBoolean("online")));Object seen=pd.get("lastSeen");item.put("lastSeen",seen instanceof com.google.firebase.Timestamp?((com.google.firebase.Timestamp)seen).toDate().toString():"");presenceItems.put(item);}catch(Exception ignored){}}
                    try{JSONObject out=new JSONObject();out.put("success",true);out.put("items",presenceItems);pushBatchPresenceUpdate(batchId,out.toString());}catch(Exception ignored){}
                });
                batchPresenceListeners.put(batchId,presence);respond(cb,success("Batch chat connected."));
            }).addOnFailureListener(e->respond(cb,error(message(e))));
        }
        @JavascriptInterface public void stopBatchChatListener(String batchId) {
            ListenerRegistration old=batchChatListeners.remove(batchId);if(old!=null)old.remove();ListenerRegistration presence=batchPresenceListeners.remove(batchId);if(presence!=null)presence.remove();writeBatchPresence(batchId,false);
        }
        private void pushBatchChatUpdate(String batchId,String payload) {
            runOnUiThread(()->{if(webView!=null)webView.evaluateJavascript("window.onBatchChatUpdate&&window.onBatchChatUpdate("+JSONObject.quote(batchId)+","+JSONObject.quote(payload)+")",null);});
        }
        @JavascriptInterface public void signOut() { com.google.firebase.auth.FirebaseUser u=auth.getCurrentUser(); if(u!=null){for(String batchId:new java.util.ArrayList<>(batchPresenceListeners.keySet())){Map<String,Object> off=new HashMap<>();off.put("batchId",batchId);off.put("uid",u.getUid());off.put("name","Member");off.put("online",false);off.put("lastSeen",FieldValue.serverTimestamp());firestore.collection("batchPresence").document(presenceDocId(batchId,u.getUid())).set(off);}} runOnUiThread(() -> auth.signOut()); }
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
    @Override protected void onDestroy() {
        for(ListenerRegistration listener:roomChatListeners.values()) listener.remove();
        for(ListenerRegistration listener:batchChatListeners.values()) listener.remove();
        for(ListenerRegistration listener:batchPresenceListeners.values()) listener.remove();
        batchChatListeners.clear();
        roomChatListeners.clear();
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}