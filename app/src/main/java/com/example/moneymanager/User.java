package com.example.moneymanager;

public class User {
    public String uid;
    public String fullName;
    public String email;
    public String passwordHash;
    public String passwordSalt;
    public String dob;
    public String address;
    public String nidNumber;
    public long createdAt;
    public long updatedAt;
    public long cloudSyncedAt;

    public User(String uid, String fullName, String email, String passwordHash, String passwordSalt) {
        this(uid, fullName, email, passwordHash, passwordSalt, "", "", "");
    }

    public User(String uid, String fullName, String email, String passwordHash, String passwordSalt,
                String dob, String address, String nidNumber) {
        this.uid = uid;
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.passwordSalt = passwordSalt;
        this.dob = dob == null ? "" : dob;
        this.address = address == null ? "" : address;
        this.nidNumber = nidNumber == null ? "" : nidNumber;
        long now = System.currentTimeMillis();
        this.createdAt = now;
        this.updatedAt = now;
        this.cloudSyncedAt = 0L;
    }

    public boolean hasIdentityDetails() {
        return !isBlank(dob) && !isBlank(address) && !isBlank(nidNumber);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
