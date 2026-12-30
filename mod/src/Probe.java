package ru.presence.bridge;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.cert.CertificateFactory;
import javax.net.ssl.*;
public final class Probe {
 public static void main(String[] args){System.out.println(run());}
 public static String run(){return exchange(null);}
 static boolean configured(){
  String local=System.getenv("LOCALAPPDATA");
  if(local==null)return false;
  Path folder=Path.of(local,"ThePresence","bridge4");
  return Files.isRegularFile(folder.resolve("pc.p12")) && Files.isRegularFile(folder.resolve("alienware.pem"));
 }
 public static String request(String command){
  String result=exchange(command);
  return result.startsWith("presence/6 ") || result.startsWith("presence/8 ") || result.startsWith("presence/9 ")?result:"";
 }
 static String exchange(String kind){
  Path folder=Path.of(System.getenv("LOCALAPPDATA"),"ThePresence","bridge4");
  if (!Files.isRegularFile(folder.resolve("alienware.pem"))) return "Автономный режим. Нужен открытый сертификат alienware.pem.";
  try {
   KeyStore keys=KeyStore.getInstance("PKCS12");
   try(InputStream in=Files.newInputStream(folder.resolve("pc.p12"))){keys.load(in,"presence-v4".toCharArray());}
   KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
   km.init(keys,"presence-v4".toCharArray());
   KeyStore trust=KeyStore.getInstance("PKCS12");trust.load(null,null);
   try(InputStream in=Files.newInputStream(folder.resolve("alienware.pem"))){
    var cert=(java.security.cert.X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(in);
    cert.checkValidity();trust.setCertificateEntry("laptop",cert);
   }
   TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tm.init(trust);
   SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(km.getKeyManagers(),tm.getTrustManagers(),null);
   try(SSLSocket s=(SSLSocket)ctx.getSocketFactory().createSocket()){
    var params=s.getSSLParameters();params.setEndpointIdentificationAlgorithm("HTTPS");s.setSSLParameters(params);
    s.setSoTimeout(12000);
    s.connect(new InetSocketAddress("192.168.1.104",48731),3000);
    s.startHandshake();
    long t=System.nanoTime();
    String line;
    if(kind==null)line="presence/6 check";
    else if(kind.startsWith("story "))line="presence/8 chat "+kind.substring(6);
    else if(kind.startsWith("say "))line="presence/9 say "+kind.substring(4);
    else line="presence/6 "+kind;
    s.getOutputStream().write((line+"\n").getBytes(StandardCharsets.US_ASCII));
    String answer=new String(s.getInputStream().readNBytes(4096),StandardCharsets.US_ASCII).trim();
    long ms=(System.nanoTime()-t)/1000000;
    if(kind!=null)return answer;
    return switch(answer){
     case "presence/6 qwen" -> "Связь установлена. Qwen ответила за "+ms+" мс с учётом сети.";
     case "presence/6 offline" -> "Связь установлена. Ответа от Qwen нет.";
     default -> "Неизвестный ответ. Автономный режим.";
    };
   }
  } catch(SSLException | GeneralSecurityException e){return "Ошибка проверки сертификатов или TLS.";}
  catch(SocketTimeoutException e){return "Время ожидания истекло. Автономный режим.";}
  catch(IOException e){return "Проверьте доступность ноутбука и файлы подключения.";}
 }
}
