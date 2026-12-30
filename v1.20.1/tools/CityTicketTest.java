import com.fangsu.ticketSystem.v2.TicketCatalogueRegistry;
import com.fangsu.ticketSystem.v2.TicketDefinitions.*;
import com.fangsu.ticketSystem.v2.TicketEngine;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** Run from v1.20.1 with java -cp "<Fangsu MTR3 1.6.0 jar>;<Gson jar>" tools/CityTicketTest.java. */
class CityTicketTest {
    private static void require(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
    private static void reject(Runnable action) {
        try { action.run(); }
        catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid trip accepted");
    }
    public static void main(String[] args) throws Exception {
        String json = Files.readString(Path.of("src/main/resources/assets/mtrlte/ticketing/presets/lted_cities.json"));
        TicketCatalogueRegistry.register(json);
        Catalogue cat = new Catalogue();
        Network net = new Network();
        net.id = "fangsu:default_mtr";
        cat.networks.put(net.id, net);
        var merge = TicketCatalogueRegistry.class.getDeclaredMethod("addMissing", Catalogue.class, Set.class, Set.class);
        merge.setAccessible(true);
        require((boolean) merge.invoke(null, cat, Set.of(), Set.of()), "Empty world did not import tickets");
        require(!(boolean) merge.invoke(null, cat, Set.of(), Set.of()), "Repeat import changed catalogue");
        Catalogue old = new Catalogue();
        old.networks.put(net.id, net);
        Product custom = new Product();
        custom.id = "mtrlte:xiamen_single";
        custom.price = 7;
        custom.enabled = false;
        old.products.put(custom.id, custom);
        String removed = "mtrlte:shenzhen_day";
        merge.invoke(null, old, Set.of(), Set.of(removed));
        require(old.products.size() == cat.products.size()-1 && !old.products.containsKey(removed), "Removed product was restored");
        require(old.products.get(custom.id) == custom && !custom.enabled && custom.price == 7, "Admin edits lost");
        Station a = new Station(), b = new Station();
        a.key = "A";
        b.key = "B";
        b.x = 900;
        require(cat.products.size() == 28, "Missing products");
        for (var entry : cat.products.entrySet()) {
            Product p = entry.getValue();
            require(entry.getKey().equals(p.id), "Registry omitted product id");
            p.validate(cat);
            Card c = new Card();
            c.product = p;
            c.balance = 100;
            c.allowance = 5;
            boolean multi = p.kind == Kind.ITINERARY;
            int trips = multi ? p.legs.size() : p.kind == Kind.SINGLE ? 1 : 2;
            if (multi) require(p.name.contains(trips+" 次卡") || trips==10, "Ride count differs from ticket face");
            if (p.kind==Kind.DAY) require(p.validDays==(p.id.endsWith("day7")?7:p.id.endsWith("day3")?3:1),"Day count");
            net.rule.mode = Pricing.MTR;
            for (int i = 0; i < trips; i++) {
                if (multi) require(TicketEngine.eligible(c, net.id, a).equals(List.of(i)), "Wrong segment");
                Card in = TicketEngine.prepareEnter(c, net, a, -1, 1000 + i).card();
                require(in.journey != null && (!multi || in.used.size() == i), "Entry consumed a ride");
                reject(() -> TicketEngine.prepareEnter(in, net, a, -1, 2000));
                var exit = TicketEngine.exit(in, net.id, b);
                Card out = exit.card();
                require(out.journey == null && (!multi || out.used.size() == i + 1), "Incorrect exit count");
                require(exit.consumed() == (i + 1 == trips && trips != 2), "Wrong ticket removal");
                reject(() -> TicketEngine.exit(out, net.id, b));
                if (multi && i == trips - 1) reject(() -> TicketEngine.prepareEnter(out, net, b, -1, 3000));
                c = out;
            }
            if (p.kind == Kind.DAY)
                require(!c.expired(999L + p.validDays * 86400000L) && c.expired(1001L + p.validDays * 86400000L), "Day pass expiry");
            net.rule.mode = Pricing.FIXED;
            net.rule.fixed = 21;
            Card fresh = new Card();
            fresh.product = p;
            fresh.balance = 100;
            fresh.allowance = 5;
            Card in = TicketEngine.prepareEnter(fresh, net, a, -1, 1000).card();
            if (multi || p.kind == Kind.SINGLE) {
                reject(() -> TicketEngine.exit(in, net.id, b));
                require(in.journey != null && in.used.isEmpty(), "Failed exit changed the ticket");
            } else if (p.kind == Kind.IC) {
                var exit = TicketEngine.exit(in, net.id, b);
                require(exit.card().balance == 79 && exit.fare() == 21, "Wrong IC charge");
            }
            System.out.println(p.id + " passed");
        }
    }
}
