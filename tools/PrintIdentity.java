import java.util.Base64;

import org.peergos.HostBuilder;
import org.peergos.RamAddressBook;

import io.libp2p.core.crypto.KeyKt;

/** One-shot printer for quarkus.ipfs.identity-private-key. Not part of the application. */
public class PrintIdentity {
    public static void main(String[] args) {
        var key = new HostBuilder(new RamAddressBook()).generateIdentity().getPrivateKey();
        System.out.println(Base64.getEncoder().encodeToString(KeyKt.marshalPrivateKey(key)));
    }
}
