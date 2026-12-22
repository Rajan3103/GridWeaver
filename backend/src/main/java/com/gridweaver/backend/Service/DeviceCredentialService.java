package com.gridweaver.backend.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.stereotype.Service;



@Service
public class DeviceCredentialService {

    private final SecureRandom secureRandom = new SecureRandom();
   public String generateToken(){
byte[] token = new byte[32];

secureRandom.nextBytes(token);
return Base64.getUrlEncoder().withoutPadding().encodeToString(token);
    }

public String hashToken(String token){
    try{
        MessageDigest digest = MessageDigest.getInstance("SHA-256");

        byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));

        return HexFormat.of().formatHex(hash);
    }

    catch(NoSuchAlgorithmException e){
        throw new IllegalStateException("SHA-256 unavailable",e);
    }
}

public boolean verifyToken(String token,String storedHash){
if(token==null|| storedHash==null){
    return false;
}
String incomingHash=hashToken(token);

return MessageDigest.isEqual(incomingHash.getBytes(StandardCharsets.UTF_8),storedHash.getBytes(StandardCharsets.UTF_8) );
}
}
