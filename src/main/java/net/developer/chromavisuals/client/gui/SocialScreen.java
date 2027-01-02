package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.gui.components.*;
import net.developer.chromavisuals.config.ModuleConfigStore;
import net.developer.chromavisuals.friends.SocialClient;
import net.developer.chromavisuals.friends.SocialHttp;
import net.developer.chromavisuals.friends.SocialClient.Message;
import net.developer.chromavisuals.friends.SocialClient.Peer;
import net.developer.chromavisuals.friends.SocialClient.Snapshot;
import net.developer.chromavisuals.module.hud.FriendsHudModule;
import net.developer.chromavisuals.module.overview.StreamerModeModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.*;
import java.util.function.Consumer;

/** All network actions go through the opt-in, origin-bound SocialClient. No game chat or command API. */
public final class SocialScreen extends FriendsWindowScreen {
    private enum Page { PEOPLE, REQUESTS, ACCOUNT, CHAT, MANAGE }
    private final Screen parent;
    private final Map<String,String> drafts = new HashMap<>();
    private Page page;
    private String relay, requestName = "", code = "", peerId = "", notice = "";
    private boolean advanced, codeMode;
    private String identity = "", originSeen = "", confirm = "";
    private boolean enabledSeen, shareSeen, recoverySeen, follow = true;
    private Snapshot previous;
    private List<Message> visibleHistory = List.of();
    private TextField compose;
    private Pending pending;
    private record Pending(String peer, String text, long after, long started) {}
    private int cursorY;

    private static String t(String en, String ru) { return ModConfig.descriptionsRussian ? ru : en; }
    public SocialScreen(Screen parent) {
        super("Chroma Social");
        this.parent = parent;
        relay = SocialClient.suggestedOrigin();
        page = SocialClient.state().self() == null ? Page.ACCOUNT : Page.PEOPLE;
        SocialClient.refreshSoon();
    }
    @Override protected int preferredWidth() { return 486; }
    @Override protected int preferredHeight() { return 336; }
    @Override public boolean isPauseScreen() { return false; }
    @Override protected void onEscape() {
        if (page == Page.CHAT || page == Page.MANAGE) navigate(Page.PEOPLE);
        else minecraft.setScreen(parent);
    }
    @Override public void removed() { SocialClient.closeChat(); purge(); super.removed(); }
    private void navigate(Page next) { navigate(next, false); }
    /** Immediate rebuilds are only used before drawing, never during widget input dispatch. */
    private void navigate(Page next, boolean beforeDraw) {
        if (next != Page.CHAT) SocialClient.closeChat();
        if (next != Page.CHAT && next != Page.MANAGE) peerId = "";
        page = next; confirm = ""; notice = ""; follow = true; advanced=false;codeMode=false;
        if(next==Page.PEOPLE || next==Page.REQUESTS)SocialClient.refreshSoon();
        scroll.resetScroll();
        if (beforeDraw) rebuildWidgets(); else requestRebuild();
    }
    private Peer peer(Snapshot s) {
        for (Peer p : s.friends()) if (p.id().equals(peerId)) return p;
        return null;
    }
    private void chat(Peer p) {
        peerId = p.id();
        SocialClient.openChat(peerId);
        navigate(Page.CHAT);
    }
    private void say(String message) { notice = message; }
    private void network(Runnable action) {
        if (SocialClient.state().busy()) { say(t("Working…", "Подожди, идёт запрос…")); return; }
        notice = ""; action.run();
    }
    private String selfId(Snapshot s) { return s.self() == null ? "" : s.self().id(); }
    private void purge() { drafts.clear(); pending = null; compose = null; requestName="";code = ""; peerId = ""; confirm = "";advanced=false;codeMode=false; visibleHistory = List.of(); }
    private boolean working() { return SocialClient.state().busy(); }

    @Override protected void buildWindow() {
        Snapshot s = SocialClient.state();
        if (!Objects.equals(originSeen, SocialClient.origin()) || !identity.equals(selfId(s))) {
            purge(); if (page == Page.CHAT || page == Page.MANAGE) page = Page.PEOPLE;
        }
        identity = selfId(s); originSeen = SocialClient.origin();
        if (s.self() == null) page = Page.ACCOUNT;
        enabledSeen = SocialClient.enabled(); shareSeen = SocialClient.shareServer(); recoverySeen=SocialClient.canForgetRejectedAccount();
        compose = null;
        addFixed(new Widgets.IconButton(Widgets.Icon.BACK,false,this::onEscape),winX+8,winY+6,21,21);
        addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE,true,this::onClose),winX+winW-29,winY+6,21,21);
        addFixed(new StatusFooter(),winX+12,winY+winH-21,winW-24,19);
        int x = winX+12, y = addModeTabs(parent,true), width = winW-24;
        int third = (width-8)/3;
        tab(Page.PEOPLE, t("Friends","Друзья"),x,y,third,s.self()!=null);
        tab(Page.REQUESTS,t("Requests","Заявки") + (s.incoming().isEmpty()?"":" ("+s.incoming().size()+")"),x+third+4,y,third,s.self()!=null);
        tab(Page.ACCOUNT,t("Privacy","Профиль"),x+2*(third+4),y,width-2*(third+4),true);
        int top = y+26, bottom = winY+winH-23;
        if (page == Page.REQUESTS && s.self()!=null) {
            int bw = Math.min(112,width/3);
            TextField f = codeMode
                    ? field(t("Public friend code","Код друга"),12,code,v->code=v,this::request)
                    : field(t("Minecraft nickname","Ник Minecraft"),16,requestName,v->requestName=v,this::request);
            addField(f,x,top,width-bw-5,23);
            addFixed(new Widgets.Button(t("Request","Пригласить"),Widgets.Button.PRIMARY,this::request),x+width-bw,top,bw,23);
            top += 28;
        } else if (page == Page.CHAT && peer(s)!=null) {
            Peer p = peer(s);
            addFixed(new Identity(p,false),x,top,width-69,25);
            addFixed(new Widgets.Button(t("Manage","Действия"),Widgets.Button.NEUTRAL,()->navigate(Page.MANAGE)),x+width-66,top,66,23);
            top += 29; bottom -= 28;
            String chatId = peerId;
            compose = field(t("Private message","Личное сообщение"),1000,drafts.getOrDefault(chatId,""),v->drafts.put(chatId,v),this::send);
            int bw = Math.min(78,width/3);
            addField(compose,x,bottom+4,width-bw-5,23);
            addFixed(new Widgets.Button(t("Send","Отправить"),Widgets.Button.PRIMARY,this::send),x+width-bw,bottom+4,bw,23);
        }
        scroll.setBounds(x,top,width-7,Math.max(12,bottom-top));
        body(s);
    }
    private void tab(Page target, String title, int x,int y,int w,boolean active) {
        boolean selected = target == page || target==Page.PEOPLE && (page==Page.CHAT||page==Page.MANAGE);
        Widgets.Button b=addFixed(new Widgets.Button(title,selected?Widgets.Button.PRIMARY:Widgets.Button.NEUTRAL,
                ()->navigate(target)),x,y,w,22);
        b.enabled=active;
    }
    private static TextField field(String hint,int limit,String value,Consumer<String> changed,Runnable enter) {
        TextField f=new TextField(hint).maxLength(limit).onChange(changed);
        if(enter!=null) f.onEnter(enter);
        f.setValue(value); return f;
    }
    private int width() { return scroll.w-1; }
    private void line(UiElement e,int h) { e.size(width(),h); scroll.add(e,0,cursorY);cursorY+=h+4; }
    private void note(String text) {
        Widgets.TextBlock b=new Widgets.TextBlock(font,text,width()-2,UiTheme.TEXT_DIM);
        line(b,b.h);
    }
    private void action(String title,int style,Runnable fn) { line(new Widgets.Button(title,style,fn),22); }
    private void edit(String hint,String value,int limit, Consumer<String> change,Runnable enter) {
        TextField f=registerScrollField(field(hint,limit,value,change,enter));line(f,23);
    }
    private void body(Snapshot s) {
        previous=s;
        clearScrolledElements();
        cursorY=0;
        switch(page) {
            case PEOPLE -> people(s);
            case REQUESTS -> requests(s);
            case ACCOUNT -> account(s);
            case CHAT -> conversation(s);
            case MANAGE -> manage(s);
        }
        scroll.addPadding(3);
    }
    private void people(Snapshot s) {
        var hud=FriendsHudModule.INSTANCE;
        line(new Widgets.ToggleRow(t("Show offline friends","Показывать друзей офлайн"),"",hud.showOffline::get,
                v->{hud.showOffline.set(v);ModuleConfigStore.save();previous=null;},width()),23);
        if(!s.fresh()) note(t("Connection is stale. Online status and server are hidden until the relay replies.",
                "Нет свежих данных. Статус и сервер скрыты до ответа сервиса."));
        int seen=0;
        for (Peer p: s.friends().stream().sorted(Comparator.comparing(Peer::online).reversed()
                .thenComparing(Peer::name,String.CASE_INSENSITIVE_ORDER).thenComparing(Peer::id)).toList()) {
            if((!s.fresh()||!p.online())&&!hud.showOffline.get()) continue;
            line(new Identity(p,true),32);seen++;
        }
        if(seen==0 && (s.fresh()||s.friends().isEmpty())) note(s.friends().isEmpty()
                ? t("Add a friend's Minecraft nickname in Requests.","Добавь друга по нику Minecraft во вкладке «Заявки».")
                : t("No friends online. Enable offline friends above to open their chats.","Сейчас никого нет онлайн. Включи показ офлайн-друзей, чтобы открыть их чаты."));
    }
    private void request() {
        if(codeMode){
            String id=code.strip().toLowerCase(Locale.ROOT);
            if(!id.matches("[0-9a-f]{12}")){say(t("Enter the full friend code.","Введи полный код друга."));return;}
            if(id.equalsIgnoreCase(identity)){say(t("That is your own code.","Это твой собственный код."));return;}
            network(()->SocialClient.request(id));return;
        }
        String name=requestName.strip();
        if(!SocialClient.validNickname(name)){
            say(t("Enter a Minecraft nickname (1–16 letters, digits or _).","Введи ник Minecraft: 1–16 латинских букв, цифр или _."));return;
        }
        network(()->SocialClient.requestByName(name));
    }
    private void requests(Snapshot s) {
        note(codeMode?t("Use a code only if names are duplicated or the custom relay is old.",
                "Код нужен только при совпадающих никах или на старом сервисе.")
                :t("Enter your friend's exact Minecraft nickname. They must be connected to the same Chroma service.",
                "Введи точный ник друга Minecraft. Он должен быть подключён к тому же сервису Chroma."));
        action(codeMode?t("Use Minecraft nickname","Добавлять по нику"):t("Advanced · friend code","Дополнительно · код друга"),
                Widgets.Button.NEUTRAL,()->{codeMode=!codeMode;notice="";requestRebuild();});
        if(s.incoming().isEmpty()&&s.outgoing().isEmpty()) {
            note(t("No invitations yet. Only accepted friends can see your presence or send messages.",
                    "Заявок пока нет. Только после взаимного добавления виден онлайн и доступны сообщения."));
            return;
        }
        if(!s.incoming().isEmpty()) note(t("INCOMING","ВХОДЯЩИЕ"));
        for(Peer p:s.incoming()){
            line(new Identity(p,false),28);
            pair(t("Accept","Принять"),Widgets.Button.PRIMARY,()->network(()->SocialClient.accept(p.id())),
                    t("Decline","Отклонить"),Widgets.Button.NEUTRAL,()->network(()->SocialClient.remove(p.id())));
            action(t("Block this account","Заблокировать аккаунт"),Widgets.Button.NEUTRAL,()->confirmPeer(p, "blockRequest"));
        }
        if(!s.outgoing().isEmpty()) note(t("SENT","ОТПРАВЛЕННЫЕ"));
        for(Peer p:s.outgoing()){
            line(new Identity(p,false),28);
            action(t("Cancel invitation","Отменить заявку"),Widgets.Button.NEUTRAL,()->network(()->SocialClient.remove(p.id())));
        }
    }
    private void pair(String a,int styleA,Runnable first,String b,int styleB,Runnable second) {
        int left=(width()-5)/2;
        scroll.add(new Widgets.Button(a,styleA,first).size(left,22),0,cursorY);
        scroll.add(new Widgets.Button(b,styleB,second).size(width()-left-5,22),left+5,cursorY);cursorY+=26;
    }
    private static String gameNickname(){
        var user=Minecraft.getInstance().getUser();return user==null?"":Objects.toString(user.getName(),"");
    }
    private static String shownNickname(String actual){
        return StreamerModeModule.hideName()?t("Hidden by Streamer Mode","Скрыто режимом стримера"):actual;
    }
    private void showAdvancedToggle(){
        action(advanced?t("Hide advanced settings","Скрыть дополнительные настройки"):t("Advanced settings","Дополнительные настройки"),
                Widgets.Button.NEUTRAL,()->{advanced=!advanced;notice="";requestRebuild();});
    }
    private String serviceLabel(String selected){
        return SocialClient.OFFICIAL_ORIGIN.equals(SocialHttp.origin(selected))?
                t("Official Chroma · Free beta","Официальная Chroma · Бесплатная бета"):t("Custom Chroma service","Свой сервис Chroma");
    }
    private void account(Snapshot s) {
        String game=gameNickname();
        if(!SocialClient.enabled()) {
            if(SocialClient.disconnectNotSaved()){
                Widgets.TextBlock warning=new Widgets.TextBlock(font,t(
                        "Chroma Social is off for this game session, but disconnect could not be saved. The old connection or server sharing may return after restart. Check storage and file permissions, then retry saving the disconnect.",
                        "Chroma Social выключен на этот запуск, но не удалось сохранить отключение. После перезапуска может вернуться прежнее подключение или показ сервера. Проверь место и права доступа, затем повтори сохранение отключения."),
                        width()-2,UiTheme.WARNING);
                line(warning,warning.h);
                action(t("Retry saving disconnect","Повторить сохранение отключения"),Widgets.Button.NEUTRAL,
                        ()->network(()->{SocialClient.disable();requestRebuild();}));
            }
            note(serviceLabel(relay));
            line(new NicknameCard(t("YOUR MINECRAFT NICKNAME","ТВОЙ НИК MINECRAFT"),game),42);
            String saved=SocialClient.savedDisplayName(relay);
            if(!saved.isEmpty()&&!saved.equals(game))note(t("Your existing Chroma profile will be kept. You can update its nickname after reconnecting.",
                    "Существующий профиль Chroma сохранится. После входа можно обновить его ник."));
            note(t("Connect to share your Minecraft nickname and Chroma presence. Chat works across servers after the other player accepts. Your TAB list stays on this device. Nicknames are unverified; the relay can read messages (no E2EE).",
                    "При подключении сервису передаются игровой ник и статус в Chroma. Чат между серверами откроется после принятия заявки. Локальный список ников не отправляется. Ник не проверяется; оператор может читать переписку (нет сквозного шифрования)."));
            action(t("Connect to Chroma Social","Подключиться к Chroma Social"),Widgets.Button.PRIMARY,this::connect);
            showAdvancedToggle();
            if(advanced){
                note(t("Relay address (HTTPS; HTTP only on localhost). Friends must use the same service.",
                        "Адрес сервиса (HTTPS; HTTP только локально). У друзей должен быть один сервис."));
                edit("https://…",relay,256,v->relay=v,null);
                action(t("Use official Chroma relay","Официальный сервис Chroma"),Widgets.Button.NEUTRAL,this::useOfficialRelay);
                note(t("The official free beta uses shared limits. A different relay creates a separate identity; no credentials move.",
                        "У бесплатной беты общие лимиты. Другой сервис создаёт отдельный аккаунт; ключи не переносятся."));
            }
            return;
        }
        if(s.self()==null){
            if(SocialClient.canForgetRejectedAccount()){
                note(t("The relay rejected your saved login. You can keep this profile and try again later, or forget it locally to register a new one.",
                        "Сервис отклонил сохранённый вход. Можно сохранить профиль и попробовать позже или забыть его и создать новый."));
                if(confirm.equals("forgetRejected")){
                    note(t("Forget only this device's saved profile? You will lose access to its old friends and chats. This does not delete the account on the relay. Other services are unaffected.",
                            "Забыть сохранённый профиль только на этом устройстве? Доступ к старым друзьям и чатам будет потерян. Аккаунт на сервере не удаляется; другие сервисы не затрагиваются."));
                    pair(t("Forget locally","Забыть локально"),Widgets.Button.DANGER,()->{
                        if(SocialClient.forgetRejectedAccount()){purge();navigate(Page.ACCOUNT);}
                    },t("Keep profile","Сохранить профиль"),Widgets.Button.NEUTRAL,()->{confirm="";requestRebuild();});
                }else action(t("Forget invalid local profile…","Забыть недействительный профиль…"),
                        Widgets.Button.NEUTRAL,()->{confirm="forgetRejected";requestRebuild();});
            }else note(t("Waiting for the selected service. Keep your saved profile. Local TAB nicknames still work.",
                    "Ожидаем ответ сервиса. Сохрани профиль: локальный список ников из TAB работает и без облака."));
        } else {
            line(new Identity(s.self(),false),32);
            if(SocialClient.validNickname(game)&&!game.equals(s.self().name())){
                note(t("Your Chroma nickname differs from the current Minecraft nickname. Updating preserves your account, friends and chat.",
                        "Ник Chroma отличается от игрового. При обновлении аккаунт, друзья и переписка сохранятся."));
                line(new NicknameCard(t("CURRENT MINECRAFT NICKNAME","ТЕКУЩИЙ НИК MINECRAFT"),game),35);
                action(t("Use current Minecraft nickname","Обновить на игровой ник"),Widgets.Button.PRIMARY,()->{
                    String actual=gameNickname();if(SocialClient.validNickname(actual))network(()->SocialClient.renameCurrent(actual));
                });
            }
            line(new Widgets.ToggleRow(t("Share my Minecraft server","Показывать мой сервер"),"",SocialClient::shareServer,
                    v->network(()->SocialClient.setShareServer(v)),width()),24);
            note(t("Only accepted friends can see your server. Sharing is off by default and paused by Streamer Mode → Hide Server.",
                    "Сервер видят только взаимные друзья. По умолчанию показ выключен. Режим стримера → «Скрывать сервер» приостанавливает показ."));
            if (!s.blocked().isEmpty()) {
                note(t("BLOCKED ACCOUNTS","ЗАБЛОКИРОВАННЫЕ"));
                for (Peer excluded : s.blocked()) {
                    line(new Identity(excluded,false),28);
                    action(t("Unblock","Разблокировать"),Widgets.Button.NEUTRAL,()->network(()->SocialClient.unblock(excluded.id())));
                }
            }
        }
        note(serviceLabel(SocialClient.origin()));
        note(t("Online means connected to Chroma Social, not all Minecraft. The official free beta has shared limits.",
                "Онлайн — это подключение к Chroma Social, а не ко всему Minecraft. У бесплатной беты общие лимиты."));
        showAdvancedToggle();
        if(advanced){
            note(t("Relay: ","Сервис: ")+SocialText.safe(Objects.toString(SocialClient.origin(),""),256));
            if(s.self()!=null){
                action(t("Copy my public friend code","Скопировать мой код друга"),Widgets.Button.NEUTRAL,()->{
                    minecraft.keyboardHandler.setClipboard(s.self().id());say(t("Friend code copied.","Код друга скопирован."));
                });
                note(t("Only use a friend code for duplicate nicknames or legacy relays. The operator can read stored messages.",
                        "Код нужен для совпадающих ников или старого сервиса. Оператор может читать переписку."));
            }
        }
        action(t("Disconnect (keep account)","Отключиться (сохранить аккаунт)"),Widgets.Button.NEUTRAL,()->{
            SocialClient.disable(); purge();navigate(Page.ACCOUNT);
        });
        if(s.self()!=null && advanced) {
            if(confirm.equals("delete")){
                note(t("Delete this social account, friends and messages on this relay? This cannot be undone.",
                        "Удалить аккаунт Chroma Social, друзей и сообщения на этом сервисе? Это необратимо."));
                pair(t("Delete account","Удалить аккаунт"),Widgets.Button.DANGER,()->network(SocialClient::deleteAccount),
                        t("Keep it","Отмена"),Widgets.Button.NEUTRAL,()->{confirm="";requestRebuild();});
            } else action(t("Delete social account…","Удалить аккаунт Chroma Social…"),Widgets.Button.NEUTRAL,()->{confirm="delete";requestRebuild();});
        }
    }
    private void useOfficialRelay(){
        if(SocialClient.enabled()||SocialClient.state().busy())return;
        relay=SocialClient.OFFICIAL_ORIGIN;requestRebuild();
    }
    private void connect() {
        String url=SocialHttp.origin(relay),saved=SocialClient.savedDisplayName(url),name=gameNickname();
        if(url.isEmpty()||(saved.isEmpty()&&!SocialClient.validNickname(name))){
            say(t("Current nickname or service is unavailable. Check advanced settings.","Игровой ник или сервис недоступен. Проверь дополнительные настройки."));return;
        }
        // Existing identities stay on their original service. Updating a saved name is a separate action.
        network(()->SocialClient.configure(url,saved.isEmpty()?name:saved));
    }
    private final class NicknameCard extends UiElement {
        final String label,nickname;
        NicknameCard(String label,String nickname){this.label=label;this.nickname=nickname;}
        @Override public void render(GuiGraphicsExtractor g,Font font,float dt){
            UiTheme.rrect(g,x,y,w,h,6,UiTheme.CARD);
            UiTheme.textFit(g,font,label,x+8,y+5,w-16,UiTheme.TEXT_DIM);
            String shown=nickname.isEmpty()?t("Unavailable","Недоступен"):shownNickname(nickname);
            literal(g,font,shown,x+8,y+18,w-16,UiTheme.accentLight());
        }
    }
    private void confirmPeer(Peer p,String key) {
        peerId=p.id();navigate(Page.MANAGE);confirm=key;
    }
    private void manage(Snapshot s) {
        Peer target=peer(s);
        if(target==null && confirm.equals("blockRequest"))
            for(Peer p:s.incoming())if(p.id().equals(peerId)){target=p;break;}
        if(target==null){navigate(Page.PEOPLE);return;}
        final Peer p=target;
        line(new Identity(p,false),32);
        if(confirm.isEmpty()) {
            action(t("Return to chat","Вернуться в чат"),Widgets.Button.PRIMARY,()->chat(p));
            showAdvancedToggle();
            action(t("Remove friend…","Удалить из друзей…"),Widgets.Button.NEUTRAL,()->confirmPeer(p,"remove"));
            action(t("Block friend…","Заблокировать…"),Widgets.Button.NEUTRAL,()->confirmPeer(p,"block"));
        } else {
            boolean remove=confirm.equals("remove");
            note(remove?t("Remove this friendship? Private chat and shared presence will no longer be available.",
                    "Удалить друга? Переписка и статус больше не будут доступны."):
                    t("Block this account? It will no longer be able to contact you.","Заблокировать этот аккаунт? Он больше не сможет с тобой связаться."));
            pair(remove?t("Remove","Удалить"):t("Block","Блокировать"),Widgets.Button.DANGER,
                    ()->network(()->{if(remove)SocialClient.remove(p.id());else SocialClient.block(p.id());}),
                    t("Cancel","Отмена"),Widgets.Button.NEUTRAL,()->navigate(Page.PEOPLE));
        }
    }
    private void send() {
        Snapshot s=SocialClient.state();Peer p=peer(s);
        if(page!=Page.CHAT||s.self()==null||p==null||!p.id().equals(SocialClient.chatPeer())) return;
        String text=drafts.getOrDefault(peerId,"").strip();
        if(text.isEmpty()||text.codePointCount(0,text.length())>500||!text.equals(SocialText.safe(text,500))){
            say(t("Use 1–500 plain-text characters on one line.","Сообщение: 1–500 обычных символов, одна строка."));return;
        }
        if(working()||pending!=null){say(t("Waiting for the service…","Ожидание ответа сервиса…"));return;}
        // A matching text in downloaded history is not proof that this send succeeded.
        long after=SocialClient.acknowledgedSendId();
        pending=new Pending(peerId,text,after,System.nanoTime());
        follow=true;notice="";
        SocialClient.send(peerId,text);
    }
    private void conversation(Snapshot s) {
        Peer p=peer(s);
        if(p==null||s.self()==null){navigate(Page.PEOPLE);return;}
        visibleHistory=SocialClient.messages();
        if(p.id().equals(SocialClient.chatPeer())){
            for(Message m:visibleHistory){
                boolean mine=s.self().id().equals(m.from())&&p.id().equals(m.to());
                boolean theirs=s.self().id().equals(m.to())&&p.id().equals(m.from());
                if(!(mine||theirs))continue;
                Bubble b=new Bubble(mine,m.text());line(b,b.h);
            }
        }
        if(cursorY==0)note(t("No messages here yet. Messages stay in Chroma Social, not Minecraft chat.",
                "Сообщений пока нет. Переписка идёт через Chroma Social, не через игровой чат."));
        if(follow)scroll.mouseScrolled(scroll.x+1,scroll.y+1,-1_000_000);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if(page==Page.CHAT&&dy>0&&scroll.contains(x/ui,y/ui))follow=false;
        return super.mouseScrolled(x,y,dx,dy);
    }
    @Override protected void frameUpdate() {
        Snapshot s=SocialClient.state();
        if(enabledSeen!=SocialClient.enabled()||recoverySeen!=SocialClient.canForgetRejectedAccount()
                ||!identity.equals(selfId(s))||!Objects.equals(originSeen,SocialClient.origin())) {
            boolean joined=identity.isEmpty()&&s.self()!=null;
            if(joined)page=Page.PEOPLE;
            // A deferred rebuild here would render the previous account's fields and bubbles once.
            rebuildWidgets();return;
        }
        if(pending!=null){
            var q=pending;
            boolean received=s.self()!=null && SocialClient.acknowledgedSendId()>q.after();
            if(received){
                if(drafts.getOrDefault(q.peer(),"").strip().equals(q.text())){
                    drafts.remove(q.peer());
                    if(page==Page.CHAT && q.peer().equals(peerId) && compose!=null)compose.setValue("");
                }
                pending=null;notice="";
            } else if((!s.busy() && s.error()!=null && !s.error().isEmpty()) || System.nanoTime()-q.started()>30_000_000_000L) {
                pending=null;say(t("Send not confirmed. Draft kept; check history before retrying.",
                        "Отправка не подтверждена. Черновик сохранён; проверь историю перед повтором."));
            }
        }
        if (previous != null && !previous.friends().equals(s.friends()) && !drafts.isEmpty()) {
            Set<String> accepted = new HashSet<>();
            for (Peer friend : s.friends()) accepted.add(friend.id());
            drafts.keySet().retainAll(accepted);
        }
        if(page==Page.CHAT && (peer(s)==null || !peerId.equals(SocialClient.chatPeer()))){
            drafts.remove(peerId);pending=null;navigate(Page.PEOPLE,true);return;
        }
        if(page==Page.ACCOUNT){
            shareSeen=SocialClient.shareServer();
            if(s.self()!=null && (previous==null || !Objects.equals(previous.self(),s.self()) || !previous.blocked().equals(s.blocked()))) body(s);
            return; // Keep focus while typing: polling must not rebuild account fields.
        }
        boolean changed=previous==null || previous.fresh()!=s.fresh() || !previous.friends().equals(s.friends()) || !previous.incoming().equals(s.incoming())
                || !previous.outgoing().equals(s.outgoing()) || page==Page.CHAT && !visibleHistory.equals(SocialClient.messages());
        if(changed){body(s); if(page==Page.REQUESTS)requestRebuild();}
    }
    @Override protected void drawChrome(GuiGraphicsExtractor g,int mx,int my,float dt) {
        int w=winW-24;
        Snapshot s=SocialClient.state();
        String badge=s.self()!=null?(s.fresh()?t("CONNECTED","В СЕТИ"):t("NO SIGNAL","НЕТ СВЯЗИ")):SocialClient.enabled()?t("CONNECTING","СОЕДИНЕНИЕ"):t("OFF","ВЫКЛ");
        if(s.error()!=null&&!s.error().isBlank()&&(SocialHttp.isLinkCode(s.error())||s.error().equals("unauthorized")))badge=t("UNAVAILABLE","НЕТ СВЯЗИ");
        int bw=Math.min(w/3,Math.max(35,UiTheme.width(font,badge)+12));
        int badgeX=winX+winW-35-bw, titleX=winX+36;
        String title="Chroma Social";
        if(net.developer.chromavisuals.client.ModFont.widthBold(font,title)>badgeX-titleX-7) title="Chroma";
        UiTheme.textBold(g,font,title,titleX,winY+12,UiTheme.TEXT);
        UiTheme.rrect(g,badgeX,winY+7,bw,17,7,UiTheme.CARD);
        UiTheme.textCentered(g,font,UiTheme.fit(font,badge,bw-10),badgeX+bw/2,winY+12,UiTheme.TEXT_DIM);
        g.fill(winX+1,winY+HEADER_H-1,winX+winW-1,winY+HEADER_H,UiTheme.BORDER);
    }

    /** Long network/validation feedback remains readable without shrinking the chat viewport. */
    private final class StatusFooter extends UiElement {
        @Override public void render(GuiGraphicsExtractor g,Font font,float dt) {
            Snapshot s=SocialClient.state();
            boolean unsavedDisconnect=SocialClient.disconnectNotSaved();
            String code=unsavedDisconnect?"disconnect_not_saved":s.error();boolean error=code!=null&&!code.isBlank();
            String footer=unsavedDisconnect?errorText(code):!notice.isEmpty()?notice:error?errorText(code):pending!=null?t("Sending…","Отправка…"):
                    s.busy()?t("Contacting relay…","Ожидание ответа сервиса…"):
                    t("CHROMA SOCIAL  ·  Friends only","CHROMA SOCIAL  ·  Только для друзей");
            int color=error||!notice.isEmpty()?UiTheme.WARNING:UiTheme.TEXT_DIM;
            boolean clipped=UiTheme.width(font,footer)>w;
            this.clippedTooltip(clipped?footer:null);
            UiTheme.textFit(g,font,footer,x,y+6,w-(clipped?19:0),color);
            if(clipped){
                // Explicit hover-help affordance for a long status; no relayout or click side effect.
                UiTheme.rrect(g,x+w-15,y+2,15,15,5,UiTheme.CARD);
                UiTheme.textCentered(g,font,"?",x+w-7,y+6,hovered?UiTheme.TEXT:color);
            }
        }
    }
    private static String errorText(String code) {
        return switch(code) {
            case "disconnect_not_saved"->t("Off now; restart may reconnect. Disconnect was not saved.","Сейчас выключено; отключение не записано. После перезапуска может подключиться.");
            case "store_unavailable"->t("Relay temporarily unavailable. Retrying when allowed.","Сервис временно недоступен. Повторим запрос позже.");
            case "save_failed"->t("Could not save settings locally. Check storage and file permissions.","Не удалось сохранить настройки. Проверь свободное место и права доступа.");
            case "invalid_origin"->t("Use an HTTPS relay address (HTTP only on localhost).","Нужен адрес HTTPS (HTTP только на localhost).");
            case "invalid_name"->t("Use 1–16 Latin letters, digits or underscores.","Ник: 1–16 латинских букв, цифр или _.");
            case "invalid_peer"->t("This nickname/code is invalid or belongs to you.","Некорректный ник/код или это твой аккаунт.");
            case "not_found"->t("Player not found. Check their nickname and service; old relays may need a code.","Игрок не найден. Проверь ник и сервис; у старого сервиса может требоваться код.");
            case "ambiguous_name"->t("Several players have this nickname. Use the advanced friend code.","Несколько игроков с таким ником. Используй дополнительный способ по коду.");
            case "invalid_message"->t("Use up to 500 plain-text characters.","Не более 500 обычных символов.");
            case "invalid_server"->t("Cannot share that server address.","Этот адрес сервера показать нельзя.");
            case "unauthorized"->t("Account unavailable. Check relay settings.","Нет доступа к аккаунту. Проверь настройки сервиса.");
            case "not_friends","forbidden"->t("This action requires an accepted friendship.","Нужно взаимное добавление в друзья.");
            case "no_request"->t("This request is no longer pending.","Эта заявка уже недоступна.");
            case "already_friends"->t("Already friends.","Вы уже друзья.");
            case "state_refresh_pending"->t("Action saved. The list will refresh when the relay is available.","Действие сохранено. Список обновится, когда сервис ответит.");
            case "rate_limited"->t("Too many requests. Try later.","Слишком часто. Попробуй позже.");
            case "limit_reached"->t("The service's limit has been reached.","Достигнут лимит сервиса.");
            case "network_dns"->t("Service name could not be resolved. Your saved profile is unchanged.","Не удалось определить сетевой адрес сервиса. Сохранённый профиль не изменён.");
            case "network_connect"->t("Connection to the service failed. Local TAB nicknames are still available.","Не удалось подключиться к сервису. Локальные ники из TAB по-прежнему доступны.");
            case "network_timeout"->t("The service did not reply in time. Check chat history before resending a message.","Истекло время ожидания. Перед повторной отправкой проверь историю чата.");
            case "network_tls"->t("Secure connection failed. Check your clock and network. Keep certificate checks enabled.","Не удалось установить защищённое соединение. Проверь время и сеть; не отключай проверку сертификатов.");
            case "network_gateway"->t("Unexpected reply on the path to the service. Do not reset your profile; local TAB still works.","Вместо ответа сервиса получен другой ответ. Не сбрасывай профиль: локальные ники из TAB доступны.");
            case "invalid_response"->t("Unreadable or oversized reply. Keep your profile and check again later.","Не удалось прочитать ответ, либо он слишком большой. Сохрани профиль и проверь позже.");
            case "request_cancelled"->t("Request interrupted. Check chat history before resending.","Запрос прерван. Перед повторной отправкой проверь историю чата.");
            case "service_offline"->t("Relay unavailable. Check the address and connection.","Нет связи. Проверь адрес сервиса и подключение.");
            default->t("Social request failed. Check your settings.","Запрос не выполнен. Проверь настройки сервиса.");
        };
    }

    private final class Identity extends UiElement {
        private final Peer person;
        private final boolean roster;
        private Identity(Peer p,boolean roster){this.person=p;this.roster=roster;}
        @Override public void render(GuiGraphicsExtractor g,Font font,float dt){
            boolean fresh=SocialClient.state().fresh();
            int color=roster && fresh ? FriendsHudModule.INSTANCE.color(person.online()) : UiTheme.TEXT;
            UiTheme.rrect(g,x,y,w,h,5,hovered&&roster?UiTheme.CARD_HOVER:UiTheme.CARD);
            int lead=roster?18:7;
            if(roster) {
                if(fresh && person.online())UiTheme.rrect(g,x+6,y+7,6,6,3,color);
                else UiTheme.rrectBorder(g,x+6,y+7,6,6,3,color);
            }
            var self=SocialClient.state().self();
            String shown=self!=null&&person.id().equals(self.id())?shownNickname(person.name()):rosterLabel(person.name());
            literal(g,font,SocialText.safe(shown,32),x+lead,y+4,w-lead-7,color);
            String info=(advanced||codeMode)?person.id():t("Chroma nickname · unverified","Ник Chroma · без проверки");
            String address=SocialClient.visibleServer(person.server());
            if(roster)info=!fresh?t("Status unknown","Статус неизвестен"):person.online()?
                    (address==null||address.isBlank()?t("Online","Онлайн"):t("Online · ","Онлайн · ")+address)
                    :t("Offline","Офлайн");
            literal(g,font,SocialText.safe(info,252),x+lead,y+15,w-lead-7,UiTheme.TEXT_DIM);
        }
        @Override public boolean mouseClicked(double mx,double my,int button) {
            if(!roster||button!=0) return false;
            for(Peer p:SocialClient.state().friends())if(p.id().equals(person.id())){playClick();chat(p);return true;}
            return false;
        }
    }
    private final class Bubble extends UiElement {
        private final boolean mine;private final List<String> lines;
        private Bubble(boolean own,String text){
            mine=own;lines=SocialText.wrap(text,Math.max(20,width()-35),font::width);
            h=18+lines.size()*(font.lineHeight+2);
        }
        @Override public void render(GuiGraphicsExtractor g,Font f,float dt){
            int bx=x+(mine?12:0),bw=w-12;
            UiTheme.rrect(g,bx,y,bw,h,6,mine?UiTheme.withAlpha(UiTheme.accent(),.18f):UiTheme.CARD);
            UiTheme.text(g,f,mine?t("You","Ты"):t("Friend","Друг"),bx+7,y+3,UiTheme.TEXT_DIM);
            int ly=y+15;
            for(String line:lines){literal(g,f,line,bx+7,ly,bw-14,UiTheme.TEXT);ly+=f.lineHeight+2;}
        }
    }
    private static void literal(GuiGraphicsExtractor g,Font f,String text,int x,int y,int width,int color){
        if(width>0)g.text(f,f.plainSubstrByWidth(text,width),x,y,color,false);
    }
}
