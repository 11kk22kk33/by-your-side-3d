import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import java.util.Arrays;
import java.net.URI;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Offline packer. Only an encrypted profile is written. No credentials on the command line. */
public final class PackProfile {
  public static void main(String[] args) {
    try {
      if(args.length!=3 && args.length!=5)throw new IllegalArgumentException();
      Path source=Path.of(args[0]).toRealPath();
      Path pub=Path.of(args[1]).toRealPath();
      Path output=Path.of(args[2]).toAbsolutePath().normalize();
      if(!output.getFileName().toString().equals("deskpet.service") ||
          Files.isSymbolicLink(output) || Files.size(source)>32768 ||
          Files.size(pub)>1024 || (Files.exists(output) &&
          (Files.isSameFile(output,source) || Files.isSameFile(output,pub))))throw new IllegalArgumentException();
      String input=Files.readString(source,StandardCharsets.UTF_8).replace("\ufeff","").trim();
      if(args.length==5) {
        String url=args[3], model=args[4];
        URI target=URI.create(url);
        if(!url.matches("https://[a-zA-Z0-9.:/-]+(?:[a-zA-Z0-9./_-]*)") ||
           target.getHost()==null || target.getRawUserInfo()!=null ||
           !model.matches("[a-zA-Z0-9.:/_-]{1,128}") ||
           !input.matches("[a-zA-Z0-9._/+=-]{12,2048}"))throw new IllegalArgumentException();
        input="{\"llm\":{\"enabled\":true,\"base_url\":\""+url+"\",\"model\":\""+model+
            "\",\"api_key\":\""+input+"\",\"temperature\":0.7,\"max_tokens\":120}}";
      }
      if(!input.startsWith("{") || !input.endsWith("}"))throw new IllegalArgumentException();
      byte[] plain=input.getBytes(StandardCharsets.UTF_8);
      if(plain.length>32768)throw new IllegalArgumentException();
      PublicKey publicKey=KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Files.readAllBytes(pub)));
      KeyGenerator gen=KeyGenerator.getInstance("AES");
      gen.init(256);
      SecretKey aesKey=gen.generateKey();
      Cipher wrap=Cipher.getInstance("RSA/ECB/OAEPPadding");
      wrap.init(Cipher.ENCRYPT_MODE, publicKey,
          new OAEPParameterSpec("SHA-256","MGF1",MGF1ParameterSpec.SHA1,PSource.PSpecified.DEFAULT));
      byte[] keyBytes=wrap.doFinal(aesKey.getEncoded());
      if(keyBytes.length!=256)throw new InvalidKeyException();
      byte[] iv=new byte[12];
      new SecureRandom().nextBytes(iv);
      byte[] header=java.nio.ByteBuffer.allocate(260).putInt(0x44503336).put(keyBytes).array();
      Cipher aes=Cipher.getInstance("AES/GCM/NoPadding");
      aes.init(Cipher.ENCRYPT_MODE,aesKey,new GCMParameterSpec(128,iv));
      aes.updateAAD(header);
      byte[] encrypted=aes.doFinal(plain);
      Arrays.fill(plain,(byte)0);
      Files.write(output,java.nio.ByteBuffer.allocate(272+encrypted.length).put(header).put(iv).put(encrypted).array());
      System.out.println("Encrypted device profile ready.");
    } catch (Exception ignored) {
      System.err.println("Cannot create device profile. Check the configuration format, the app public key and output location.");
      System.exit(1);
    }
  }
}
