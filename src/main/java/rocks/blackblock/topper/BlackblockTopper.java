package rocks.blackblock.topper;

import net.minecraft.server.MinecraftServer;
import rocks.blackblock.basalt.api.BasaltModule;
import rocks.blackblock.basalt.api.ContentEvents;
import rocks.blackblock.basalt.api.Registrar;

/** The Blackblock topper module: screens about what the other modules bring, as README.md says. */
public final class BlackblockTopper implements BasaltModule {

    static final String NAMESPACE = "blackblock";

    @Override
    public void register(Registrar registrar) {
        CreativeScreen.prepareAssets();
        StatisticsScreen.prepareAssets();
        TopperCommands.register();
        ContentEvents.onResourcesReloaded(Catalogue::load);
        CatalogueTests.register(registrar);
        CreativeTests.register(registrar);
        StatisticsTests.register(registrar);
    }

    @Override
    public void serverStarting(MinecraftServer server) {
        Catalogue.load(server);
    }
}
