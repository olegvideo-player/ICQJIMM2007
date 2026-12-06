import javax.microedition.midlet.*;
import javax.microedition.lcdui.*;
import javax.microedition.lcdui.game.*;
import javax.microedition.media.*;
import javax.microedition.rms.*;
import javax.microedition.io.*;
import java.io.*;
import java.util.Vector;
import java.util.Random;

public class IcqJimmMIDlet extends MIDlet {
    private IcqCanvas canvas;

    public void startApp() {
        if (canvas == null) {
            canvas = new IcqCanvas(this);
            Display.getDisplay(this).setCurrent(canvas);
            canvas.start();
        }
    }

    public void pauseApp() {}

    public void destroyApp(boolean unconditional) {
        if (canvas != null) {
            canvas.saveProfile();
            canvas.stop();
        }
        notifyDestroyed();
    }
}

class IcqCanvas extends GameCanvas implements Runnable {
    private IcqJimmMIDlet midlet;
    private boolean running = false;
    private int width = 240, height = 320;

    // 0=Вход/Рег, 1=Контакты, 2=Чат, 3=Статус, 4=Меню, 5=Клавиатура, 6=Рег Email, 7=Код Email, 8=Настройки, 9=Поддержка
    private int screen = 0;
    private int prevScreen = 0;

    private String serverHost = "icq2007-smecharik2007.mia0.amvera.tech";

    private String myUin = "100500";
    private String myNick = "Smecharik";
    private String myEmail = "";
    private String regEmail = "";
    private String regCode = "";
    private String statusBanner = "";
    private int statusBannerTimer = 0;
    private boolean isBusy = false;
    private int lastMsgId = 0;
    private int pollTimer = 40;

    private int myStatus = 0;
    private int myXStatus = 1;
    private boolean soundOn = true;
    private boolean touchEnabled = true;

    // Темы: 0=Светлая (классика Jimm), 1=Тёмная, 2=Системная
    private int themeMode = 0;
    private int tzIndex = 0;
    private final String[] TZ_NAMES = {
        "МСК/Тамбов(+3)",
        "Самара (+4)",
        "Челябинск (+5)",
        "Омск (+6)",
        "Красноярск (+7)",
        "Иркутск (+8)",
        "Якутск (+9)",
        "Владивосток (+10)"
    };
    private final int[] TZ_HOURS = { 3, 4, 5, 6, 7, 8, 9, 10 };

    // Языки: 0=RU, 1=EN, 2=KZ, 3=UA, 4=BY, 5=AR, 6=ZH
    private int lang = 0;
    private final String[] LANG_NAMES = {
        "Русский",
        "English",
        "Қазақша",
        "Українська",
        "Беларуская",
        "العربية (Arabic)",
        "中文 (Chinese)"
    };

    private int loginIndex = 0;
    private int regIndex = 0;
    private int verifyIndex = 0;
    private int contactIndex = 0;
    private int contactScroll = 0;
    private int statusIndex = 0;
    private int menuIndex = 0;
    private int settingsIndex = 0;
    private int chatScroll = 0;
    private int keyCooldown = 0;
    private int tick = 0;

    private String inputTitle = "";
    private String inputBuffer = "";
    private int inputMode = 0;
    private int kbRow = 0;
    private int kbCol = 0;
    private final String[] KB_ROWS = {
        "1234567890",
        "qwertyuiop",
        "asdfghjkl@",
        "zxcvbnm._-",
        "ЙЦУКЕНГШЩЗХ",
        "ФЫВАПРОЛДЖЭ",
        "ЯЧСМИТЬБЮ?!"
    };

    private final int[] STATUS_COLORS = {
        0x2ECC71, 0xF1C40F, 0xE74C3C, 0x3498DB, 0x95A5A6
    };

    private final String[] XSTATUS_NAMES = {
        "Нет X-статуса", "Пью кофе", "Слушаю музыку", "Играю в J2ME", "Занят делами"
    };

    private Vector cUin = new Vector();
    private Vector cNick = new Vector();
    private Vector cStatus = new Vector();
    private Vector cMood = new Vector();
    private Vector cUnread = new Vector();
    private Vector cIsReal = new Vector();

    private Vector msgAuthor = new Vector();
    private Vector msgChatUin = new Vector();
    private Vector msgTime = new Vector();
    private Vector msgText = new Vector();

    private int incomingTimer = 0;
    private String pendingBotUin = null;
    private String pendingReply = null;
    private Random rand = new Random();

    private final String[] QUICK_PHRASES = {
        "Привет! Как дела? :-)",
        "Превед медвед! :-D",
        "Расскажи анекдот!",
        "Скинь по ИК-порту *THUMBS UP*",
        "Я на Nokia сижу ;-)"
    };

    private final String[] ANEKDOTS = {
        "Башорг #1: Скинь прогу по аське! - Она 4 МБ весит, GPRS сдохнет!",
        "Башорг #2: Настоящий друг помнит твой 9-значный UIN наизусть.",
        "Башорг #3: Ты где? - В аське. - Я вижу что в аське, территориально где?!",
        "Башорг #4: В 2007 году ушло 50 руб за 5 минут в инете - это норма.",
        "Башорг #5: Только в Jimm ставишь Ушёл спать и сидишь до 4 утра."
    };

    public IcqCanvas(IcqJimmMIDlet midlet) {
        super(true);
        this.midlet = midlet;
        setFullScreenMode(true);
        if (getWidth() > 0) width = getWidth();
        if (getHeight() > 0) height = getHeight();

        initDefaultContacts();
        loadProfile();

        addMsg("100001", false, "Добро пожаловать в ICQ Jimm 2007! Твой UIN: " + myUin);
        addMsg("100003", false, "Превед! Как дела? Скинь картинку по ИК-порту :-D");
    }

    private boolean isDarkTheme() {
        if (themeMode == 1) return true;
        if (themeMode == 2) {
            try {
                int sysBg = Display.getDisplay(midlet).getColor(Display.COLOR_BACKGROUND);
                int r = (sysBg >> 16) & 0xFF;
                int g = (sysBg >> 8) & 0xFF;
                int b = sysBg & 0xFF;
                return (r + g + b) < 380;
            } catch (Exception e) {
                return false;
            }
        }
        return false;
    }

    private String tr(String key) {
        if (key.equals("login_title")) {
            if (lang == 1) return "ICQ Login & Sign Up";
            if (lang == 2) return "ICQ Кіру және тіркелу";
            if (lang == 3) return "Вхід та реєстрація ICQ";
            if (lang == 4) return "Уваход і рэгістрацыя ICQ";
            if (lang == 5) return "تسجيل الدخول ICQ";
            if (lang == 6) return "ICQ 登录与注册";
            return "Вход и регистрация ICQ";
        }
        if (key.equals("nick")) {
            if (lang == 1) return "Nick";
            if (lang == 2) return "Лақап";
            if (lang == 3) return "Нік";
            if (lang == 4) return "Нік";
            if (lang == 5) return "الاسم";
            if (lang == 6) return "昵称";
            return "Ник";
        }
        if (key.equals("status")) {
            if (lang == 1) return "Status";
            if (lang == 2) return "Күйі";
            if (lang == 3) return "Статус";
            if (lang == 4) return "Статус";
            if (lang == 5) return "الحالة";
            if (lang == 6) return "状态";
            return "Статус";
        }
        if (key.equals("connect")) {
            if (lang == 1) return "CONNECT TO ICQ";
            if (lang == 2) return "ЖЕЛІГЕ КІРУ";
            if (lang == 3) return "УВІЙТИ В МЕРЕЖУ";
            if (lang == 4) return "УВАЙСЦІ Ў СЕТКУ";
            if (lang == 5) return "اتصال بالشبكة";
            if (lang == 6) return "连接网络";
            return "ВОЙТИ В СЕТЬ";
        }
        if (key.equals("reg_email")) {
            if (lang == 1) return "SIGN UP BY EMAIL";
            if (lang == 2) return "EMAIL ТІРКЕЛУ";
            if (lang == 3) return "РЕЄСТРАЦІЯ EMAIL";
            if (lang == 4) return "РЭГІСТРАЦЫЯ EMAIL";
            if (lang == 5) return "التسجيل بالبريد";
            if (lang == 6) return "邮箱注册";
            return "РЕГИСТРАЦИЯ EMAIL";
        }
        if (key.equals("settings")) {
            if (lang == 1) return "Settings";
            if (lang == 2) return "Баптаулар";
            if (lang == 3) return "Налаштування";
            if (lang == 4) return "Налады";
            if (lang == 5) return "الإعدادات";
            if (lang == 6) return "设置";
            return "Настройки";
        }
        if (key.equals("menu")) {
            if (lang == 1) return "Menu";
            if (lang == 2) return "Мәзір";
            if (lang == 3) return "Меню";
            if (lang == 4) return "Меню";
            if (lang == 5) return "القائمة";
            if (lang == 6) return "菜单";
            return "Меню";
        }
        if (key.equals("back")) {
            if (lang == 1) return "Back";
            if (lang == 2) return "Артқа";
            if (lang == 3) return "Назад";
            if (lang == 4) return "Назад";
            if (lang == 5) return "رجوع";
            if (lang == 6) return "返回";
            return "Назад";
        }
        if (key.equals("select")) {
            if (lang == 1) return "5: Select";
            if (lang == 2) return "5: Таңдау";
            if (lang == 3) return "5: Вибрати";
            if (lang == 4) return "5: Выбраць";
            if (lang == 5) return "5: اختيار";
            if (lang == 6) return "5: 选择";
            return "5: Выбрать";
        }
        if (key.equals("write")) {
            if (lang == 1) return "Write (5)";
            if (lang == 2) return "Жазу (5)";
            if (lang == 3) return "Написати (5)";
            if (lang == 4) return "Напісаць (5)";
            if (lang == 5) return "كتابة (5)";
            if (lang == 6) return "发送 (5)";
            return "Написать (5)";
        }
        if (key.equals("touch_on")) {
            if (lang == 1) return "Touchscreen: ON";
            if (lang == 2) return "Сенсор: ҚОСУЛЫ";
            if (lang == 3) return "Сенсор: УВІМК";
            if (lang == 4) return "Сэнсар: УКЛ";
            if (lang == 5) return "اللمس: مفعل";
            if (lang == 6) return "触摸屏: 开启";
            return "Сенсор: ВКЛ";
        }
        if (key.equals("touch_off")) {
            if (lang == 1) return "Touchscreen: OFF";
            if (lang == 2) return "Сенсор: ӨШІРУЛІ";
            if (lang == 3) return "Сенсор: ВИМК";
            if (lang == 4) return "Сэнсар: ВЫКЛ";
            if (lang == 5) return "اللمس: معطل";
            if (lang == 6) return "触摸屏: 关闭";
            return "Сенсор: ВЫКЛ";
        }
        if (key.equals("theme")) {
            String val;
            if (themeMode == 0) {
                if (lang == 1) val = "Light";
                else if (lang == 2) val = "Жарық";
                else if (lang == 3) val = "Світла";
else if (lang == 4) val = "Светлая";
else if (lang == 5) val = "فاتح";
else if (lang == 6) val = "浅色";
else val = "Светлая";
} else if (themeMode == 1) {
if (lang == 1) val = "Dark";
else if (lang == 2) val = "Қараңғы";
else if (lang == 3) val = "Темна";
else if (lang == 4) val = "Цёмная";
else if (lang == 5) val = "داكن";
else if (lang == 6) val = "深色";
else val = "Тёмная";
} else {
if (lang == 1) val = "System";
else if (lang == 2) val = "Жүйелік";
else if (lang == 3) val = "Системна";
else if (lang == 4) val = "Сістэмная";
else if (lang == 5) val = "النظام";
else if (lang == 6) val = "系统";
else val = "Системная";
}
if (lang == 1) return "Theme: " + val;
if (lang == 2) return "Тақырып: " + val;
if (lang == 3) return "Тема: " + val;
if (lang == 4) return "Тэма: " + val;
if (lang == 5) return "المظهر: " + val;
if (lang == 6) return "主题: " + val;
return "Тема: " + val;
}
if (key.equals("support")) {
if (lang == 1) return "Help & Support";
if (lang == 2) return "Көмек және қолдау";
if (lang == 3) return "Допомога і підтримка";
if (lang == 4) return "Дапамога і падтрымка";
if (lang == 5) return "المساعدة والدعم";
if (lang == 6) return "帮助与支持";
return "Помощь и поддержка";
}
if (key.equals("support_mail")) {
if (lang == 1) return "Support Email:";
if (lang == 2) return "Қолдау поштасы:";
if (lang == 3) return "Ел.пошта підтримки:";
if (lang == 4) return "Эл.пошта падтрымкі:";
if (lang == 5) return "بريد الدعم:";
if (lang == 6) return "支持邮箱:";
return "Эл.почта поддержки:";
}
if (key.equals("sound")) {
if (lang == 1) return "Sound 'Uh-Oh!'";
if (lang == 2) return "Дыбыс 'О-оу!'";
if (lang == 3) return "Звук 'О-оу!'";
if (lang == 4) return "Гук 'О-оу!'";
if (lang == 5) return "الصوت";
if (lang == 6) return "提示音";
return "Звук 'О-оу!'";
}
if (key.equals("on")) {
if (lang == 1) return "ON";
if (lang == 2) return "ҚОС";
if (lang == 3) return "УВІМК";
if (lang == 4) return "УКЛ";
if (lang == 5) return "نعم";
if (lang == 6) return "开";
return "ВКЛ";
}
if (key.equals("off")) {
if (lang == 1) return "OFF";
if (lang == 2) return "ӨШІР";
if (lang == 3) return "ВИМК";
if (lang == 4) return "ВЫКЛ";
if (lang == 5) return "لا";
if (lang == 6) return "关";
return "ВЫКЛ";
}
if (key.equals("add_uin")) {
if (lang == 1) return "+ Add Friend UIN";
if (lang == 2) return "+ UIN қосу";
if (lang == 3) return "+ Додати по UIN";
if (lang == 4) return "+ Дадаць па UIN";
if (lang == 5) return "+ إضافة UIN";
if (lang == 6) return "+ 添加好友 UIN";
return "+ Добавить по UIN";
}
if (key.equals("refresh")) {
if (lang == 1) return "Refresh Online";
if (lang == 2) return "Онлайн жаңарту";
if (lang == 3) return "Оновити онлайн";
if (lang == 4) return "Абнавіць анлайн";
if (lang == 5) return "تحديث القائمة";
if (lang == 6) return "刷新在线列表";
return "Обновить онлайн";
}
if (key.equals("change_status")) {
if (lang == 1) return "Change Status";
if (lang == 2) return "Күйді ауыстыру";
if (lang == 3) return "Змінити статус";
if (lang == 4) return "Змяніць статус";
if (lang == 5) return "تغيير الحالة";
if (lang == 6) return "更改状态";
return "Сменить статус";
}
if (key.equals("auth_screen")) {
if (lang == 1) return "Login / Register";
if (lang == 2) return "Кіру / Тіркелу";
if (lang == 3) return "Вхід / Реєстрація";
if (lang == 4) return "Уваход / Рэгістрацыя";
if (lang == 5) return "تسجيل الدخول";
if (lang == 6) return "登录 / 注册";
return "Вход / Регистрация";
}
if (key.equals("send_code")) {
if (lang == 1) return "SEND CODE";
if (lang == 2) return "КОД ЖІБЕРУ";
if (lang == 3) return "НАДІСЛАТИ КОД";
if (lang == 4) return "АДПРАВІЦЬ КОД";
if (lang == 5) return "إرسال الرمز";
if (lang == 6) return "发送验证码";
return "ОТПРАВИТЬ КОД";
}
if (key.equals("verify_code")) {
if (lang == 1) return "VERIFY CODE";
if (lang == 2) return "КОДТЫ РАСТАУ";
if (lang == 3) return "ПІДТВЕРДИТИ КОД";
if (lang == 4) return "ПАЦВЕРДЗІЦЬ КОД";
if (lang == 5) return "تأكيد الرمز";
if (lang == 6) return "确认验证码";
return "ПОДТВЕРДИТЬ КОД";
}
return key;
}
private String getStatusName(int idx) {
if (lang == 1) {
String[] s = {"Online", "Away", "Do Not Disturb", "Free for Chat", "Invisible"};
return s[idx];
} else if (lang == 2) {
String[] s = {"Желіде (Online)", "Шығып кетті", "Мазаламаңыз", "Сөйлесуге дайын", "Көрінбейтін"};
return s[idx];
} else if (lang == 3) {
String[] s = {"В мережі (Online)", "Відійшов (Away)", "Не турбувати", "Готовий балакати", "Невидимий"};
return s[idx];
} else if (lang == 4) {
String[] s = {"У сетцы (Online)", "Адышоў (Away)", "Не турбаваць", "Гатовы пагаварыць", "Нябачны"};
return s[idx];
} else if (lang == 5) {
String[] s = {"متصل", "بالخارج", "ممنوع الإزعاج", "جاهز للدردشة", "مخفي"};
return s[idx];
} else if (lang == 6) {
String[] s = {"在线", "离开", "请勿打扰", "欢迎聊天", "隐身"};
return s[idx];
}
String[] s = {"В сети (Online)", "Отошёл (Away)", "Не беспокоить", "Готов поболтать", "Невидимый"};
return s[idx];
}
private void initDefaultContacts() {
addContact("100001", "Admin_ICQ", 0, "Сервер ICQ 2007 работает 24/7!", true, false);
addContact("100002", "Anekdot_Bot", 0, "Напиши мне про анекдот :)", false, false);
addContact("100003", "Masyanya_2007", 3, "Превед! Стучитесь в аську!", true, false);
addContact("100004", "Dima_NokiaN73", 1, "Сижу с Nokia N73 через GPRS", false, false);
}
private void addContact(String uin, String nick, int st, String mood, boolean unread, boolean isReal) {
for (int i = 0; i < cUin.size(); i++) {
if (cUin.elementAt(i).equals(uin)) {
cNick.setElementAt(nick, i);
cStatus.setElementAt("" + st, i);
if (unread) cUnread.setElementAt("1", i);
return;
}
}
cUin.addElement(uin);
cNick.addElement(nick);
cStatus.addElement("" + st);
cMood.addElement(mood);
cUnread.addElement(unread ? "1" : "0");
cIsReal.addElement(isReal ? "1" : "0");
}
public void saveProfile() {
try {
RecordStore rs = RecordStore.openRecordStore("IcqJimmCloudV5", true);
String payload = myUin + "|" + myNick + "|" + myStatus + "|" + myXStatus + "|" + (soundOn ? "1" : "0") + "|" + myEmail + "|" + (touchEnabled ? "1" : "0") + "|" + lang + "|" + themeMode;
byte[] b = payload.getBytes("UTF-8");
if (rs.getNumRecords() == 0) rs.addRecord(b, 0, b.length);
else rs.setRecord(1, b, 0, b.length);
rs.closeRecordStore();
} catch (Exception e) {}
}
private void loadProfile() {
try {
RecordStore rs = RecordStore.openRecordStore("IcqJimmCloudV5", false);
if (rs.getNumRecords() > 0) {
byte[] b = rs.getRecord(1);
String s = new String(b, "UTF-8");
int p1 = s.indexOf('|');
int p2 = s.indexOf('|', p1 + 1);
int p3 = s.indexOf('|', p2 + 1);
int p4 = s.indexOf('|', p3 + 1);
int p5 = s.indexOf('|', p4 + 1);
int p6 = s.indexOf('|', p5 + 1);
int p7 = s.indexOf('|', p6 + 1);
int p8 = s.indexOf('|', p7 + 1);
if (p1 > 0 && p4 > p3) {
myUin = s.substring(0, p1);
myNick = s.substring(p1 + 1, p2);
myStatus = Integer.parseInt(s.substring(p2 + 1, p3));
myXStatus = Integer.parseInt(s.substring(p3 + 1, p4));
soundOn = s.substring(p4 + 1, p5).equals("1");
myEmail = s.substring(p5 + 1, p6);
touchEnabled = s.substring(p6 + 1, p7).equals("1");
lang = Integer.parseInt(s.substring(p7 + 1, p8 > 0 ? p8 : s.length()));
if (p8 > 0) themeMode = Integer.parseInt(s.substring(p8 + 1)) % 3;
}
}
rs.closeRecordStore();
} catch (Exception e) {}
}
private void showBanner(String msg) {
statusBanner = msg;
statusBannerTimer = 85;
}
private void playSfx(final int note, final int duration) {
if (!soundOn) return;
new Thread(new Runnable() {
public void run() {
try { Manager.playTone(note, duration, 100); } catch (Exception e) {}
}
}).start();
}
private void playUhOh() {
if (!soundOn) return;
new Thread(new Runnable() {
public void run() {
try {
Manager.playTone(76, 110, 100);
Thread.sleep(125);
Manager.playTone(69, 190, 100);
} catch (Exception e) {}
}
}).start();
}
private String cloudGet(String pathAndQuery) throws IOException {
String[] schemes = { "http://", "https://" };
IOException lastEx = null;
for (int s = 0; s < schemes.length; s++) {
String url = schemes[s] + serverHost + pathAndQuery;
try {
String res = singleHttpGet(url);
if (res != null && !res.startsWith("HTTP_30") && !res.startsWith("HTTP_40") && !res.startsWith("HTTP_50")) {
return res;
}
} catch (IOException e) {
lastEx = e;
}
}
if (lastEx != null) throw lastEx;
return "CONN_FAIL";
}
private String singleHttpGet(String startUrl) throws IOException {
String currentUrl = startUrl;
for (int hops = 0; hops < 3; hops++) {
HttpConnection conn = null;
InputStream is = null;
try {
conn = (HttpConnection) Connector.open(currentUrl);
conn.setRequestMethod(HttpConnection.GET);
conn.setRequestProperty("User-Agent", "JimmJ2ME/2007");
int rc = conn.getResponseCode();
if (rc == 301 || rc == 302 || rc == 307 || rc == 308) {
String loc = conn.getHeaderField("Location");
if (loc != null && loc.length() > 0) {
currentUrl = loc;
continue;
}
}
if (rc != 200) return "HTTP_" + rc;
is = conn.openInputStream();
ByteArrayOutputStream baos = new ByteArrayOutputStream();
int ch;
while ((ch = is.read()) != -1) {
baos.write(ch);
}
return new String(baos.toByteArray(), "UTF-8").trim();
} finally {
try { if (is != null) is.close(); } catch (Exception e) {}
try { if (conn != null) conn.close(); } catch (Exception e) {}
}
}
return "REDIRECT_LOOP";
}
private void requestEmailCode(final String email) {
if (isBusy) return;
if (email.indexOf('@') < 1 || email.indexOf('.') < 3) {
showBanner("Email!");
return;
}
isBusy = true;
showBanner("Sending...");
new Thread(new Runnable() {
public void run() {
try {
String resp = cloudGet("/send_code?email=" + urlEncode(email));
if (resp.startsWith("OK")) {
playUhOh();
showBanner("Code sent!");
regCode = "";
screen = 7;
} else {
showBanner("Err: " + resp);
}
} catch (Exception e) {
showBanner("Network error!");
} finally {
isBusy = false;
}
}
}).start();
}
private void verifyEmailCode(final String email, final String code) {
if (isBusy) return;
if (code.length() < 4) {
showBanner("Code!");
return;
}
isBusy = true;
showBanner("Checking...");
new Thread(new Runnable() {
public void run() {
try {
String resp = cloudGet("/verify_code?email=" + urlEncode(email) + "&code=" + urlEncode(code) + "&nick=" + urlEncode(myNick));
if (resp.startsWith("OK|")) {
String newUin = resp.substring(3).trim();
myUin = newUin;
myEmail = email;
saveProfile();
playUhOh();
addMsg("100001", false, "Email " + email + " OK! UIN: " + myUin);
showBanner("UIN: " + myUin + "!");
screen = 1;
syncOnlineUsersAndMessages();
} else {
showBanner("Bad code!");
}
} catch (Exception e) {
showBanner("Network error!");
} finally {
isBusy = false;
}
}
}).start();
}
private void syncOnlineUsersAndMessages() {
new Thread(new Runnable() {
public void run() {
try {
String msgs = cloudGet("/get_msgs?uin=" + urlEncode(myUin) + "&after=" + lastMsgId);
if (msgs != null && !msgs.equals("EMPTY") && msgs.indexOf('|') > 0) {
Vector lines = splitLines(msgs);
boolean gotNew = false;
for (int i = 0; i < lines.size(); i++) {
String line = (String) lines.elementAt(i);
int p1 = line.indexOf('|');
int p2 = line.indexOf('|', p1 + 1);
int p3 = line.indexOf('|', p2 + 1);
if (p1 > 0 && p3 > p2) {
int id = Integer.parseInt(line.substring(0, p1));
String fromUin = line.substring(p1 + 1, p2);
String fromNick = line.substring(p2 + 1, p3);
String text = line.substring(p3 + 1);
if (id > lastMsgId) lastMsgId = id;
boolean isCurrentChat = (screen == 2 && cUin.elementAt(contactIndex).equals(fromUin));
addContact(fromUin, fromNick, 0, "UIN: " + fromUin, !isCurrentChat, true);
addMsg(fromUin, false, text);
gotNew = true;
}
}
if (gotNew) playUhOh();
}
String users = cloudGet("/who_online");
if (users != null && !users.equals("EMPTY") && users.indexOf('|') > 0) {
Vector uLines = splitLines(users);
for (int i = 0; i < uLines.size(); i++) {
String l = (String) uLines.elementAt(i);
int p1 = l.indexOf('|');
int p2 = l.indexOf('|', p1 + 1);
if (p1 > 0 && p2 > p1) {
String u = l.substring(0, p1);
String n = l.substring(p1 + 1, p2);
String on = l.substring(p2 + 1);
if (!u.equals(myUin)) {
addContact(u, n, on.equals("1") ? 0 : 4, "UIN " + u, false, true);
}
}
}
}
} catch (Exception e) {}
}
}).start();
}
private Vector splitLines(String s) {
Vector v = new Vector();
int start = 0;
for (int i = 0; i < s.length(); i++) {
if (s.charAt(i) == '\n') {
String part = s.substring(start, i).trim();
if (part.length() > 0) v.addElement(part);
start = i + 1;
}
}
String tail = s.substring(start).trim();
if (tail.length() > 0) v.addElement(tail);
return v;
}
private String urlEncode(String s) {
StringBuffer sb = new StringBuffer();
for (int i = 0; i < s.length(); i++) {
char c = s.charAt(i);
if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == (char)95 || c == '.') {
sb.append(c);
} else if (c == '@') {
sb.append("%40");
} else if (c == ' ') {
sb.append("%20");
} else {
try {
byte[] bytes = ("" + c).getBytes("UTF-8");
for (int b = 0; b < bytes.length; b++) {
int val = bytes[b] & 0xFF;
sb.append('%');
String hex = Integer.toHexString(val).toUpperCase();
if (hex.length() == 1) sb.append('0');
sb.append(hex);
}
} catch (Exception e) {
sb.append((char)95);
}
}
}
return sb.toString();
}
private void addMsg(String targetUin, boolean fromMe, String text) {
        long totalSec = (System.currentTimeMillis() / 1000L) + (TZ_HOURS[tzIndex] * 3600L);
        long daySec = totalSec % 86400L;
        if (daySec < 0) daySec += 86400L;
        int hour = (int) (daySec / 3600L);
        int min = (int) ((daySec % 3600L) / 60L);
        String time = (hour < 10 ? "0" : "") + hour + ":" + (min < 10 ? "0" : "") + min;
        msgChatUin.addElement(targetUin);
        msgAuthor.addElement(fromMe ? "1" : "0");
        msgTime.addElement(time);
        msgText.addElement(text);
    }

    private void startInput(String title, String initial, int mode) {
inputTitle = title;
inputBuffer = initial;
inputMode = mode;
if (mode == 0 || mode == 4 || mode == 5) kbRow = 0;
else if (mode == 3) kbRow = 1;
else kbRow = 4;
kbCol = 0;
screen = 5;
}
private void finishInput() {
String val = inputBuffer.trim();
if (inputMode == 0) {
if (val.length() > 0) { myUin = val; saveProfile(); }
screen = 0;
} else if (inputMode == 1) {
if (val.length() > 0) { myNick = val; saveProfile(); }
screen = 0;
} else if (inputMode == 2) {
if (val.length() > 0) sendUserMessage(contactIndex, val);
screen = 2;
} else if (inputMode == 3) {
regEmail = val;
screen = 6;
} else if (inputMode == 4) {
regCode = val;
screen = 7;
} else if (inputMode == 5) {
if (val.length() >= 4) {
addContact(val, "UIN_" + val, 0, "Added UIN", false, true);
showBanner("UIN " + val + " +");
}
screen = 1;
}
}
private void sendUserMessage(int idx, final String text) {
final String targetUin = (String) cUin.elementAt(idx);
boolean isReal = cIsReal.elementAt(idx).equals("1");
addMsg(targetUin, true, text);
chatScroll = 0;
playSfx(84, 45);
if (isReal) {
new Thread(new Runnable() {
public void run() {
try {
cloudGet("/send_msg?from=" + urlEncode(myUin) + "&to=" + urlEncode(targetUin) + "&nick=" + urlEncode(myNick) + "&text=" + urlEncode(text));
} catch (Exception e) {
showBanner("Send error");
}
}
}).start();
} else {
pendingBotUin = targetUin;
pendingReply = generateBotReply(targetUin, text);
incomingTimer = 25 + rand.nextInt(25);
}
}
private String generateBotReply(String uin, String msg) {
if (uin.equals("100001")) return "Принято, " + myNick + "! Твой UIN " + myUin + " в облаке Amvera 24/7.";
if (uin.equals("100002")) return ANEKDOTS[rand.nextInt(ANEKDOTS.length)];
if (uin.equals("100003")) return "Аффтар жжот! Пиши исчо :-D";
return "Nokia N73 и Symbian S60 - классика на века!";
}
public void start() {
running = true;
new Thread(this).start();
}
public void stop() {
running = false;
}
public void run() {
Graphics g = getGraphics();
while (running) {
long start = System.currentTimeMillis();
if (getWidth() > 0 && getWidth() != width) width = getWidth();
if (getHeight() > 0 && getHeight() != height) height = getHeight();
tick++;
if (keyCooldown > 0) keyCooldown--;
if (statusBannerTimer > 0) statusBannerTimer--;
if ((screen == 1 || screen == 2) && --pollTimer <= 0) {
pollTimer = 110;
syncOnlineUsersAndMessages();
}
if (pendingBotUin != null && pendingReply != null) {
incomingTimer--;
if (incomingTimer <= 0) {
addMsg(pendingBotUin, false, pendingReply);
for (int i = 0; i < cUin.size(); i++) {
if (cUin.elementAt(i).equals(pendingBotUin)) {
if (screen != 2 || contactIndex != i) cUnread.setElementAt("1", i);
}
}
playUhOh();
pendingBotUin = null;
pendingReply = null;
}
}
input();
if (g != null) {
render(g);
flushGraphics();
} else {
g = getGraphics();
}
long elapsed = System.currentTimeMillis() - start;
if (elapsed < 40) {
try { Thread.sleep(40 - elapsed); } catch (Exception e) {}
}
}
}
protected void pointerPressed(int x, int y) {
if (!touchEnabled) return;
if (screen == 0) {
if (y >= height - 22 && x >= width / 2) {
prevScreen = 0;
settingsIndex = 0;
screen = 8;
return;
}
for (int i = 0; i < 5; i++) {
int iy = 78 + i * 29;
if (y >= iy - 2 && y <= iy + 24) {
loginIndex = i;
handleLoginAction(i);
return;
}
}
} else if (screen == 8) {
            if (y >= height - 22 && x >= width / 2) {
                screen = prevScreen;
                return;
            }
            for (int i = 0; i < 7; i++) {
                int iy = 26 + i * 23;
                if (y >= iy && y <= iy + 21) {
                    settingsIndex = i;
                    handleSettingsAction(i);
                    return;
                }
            }
        } else if (screen == 9) {
screen = 8;
return;
} else if (screen == 6) {
if (y >= height - 22 && x >= width / 2) { screen = 0; return; }
for (int i = 0; i < 2; i++) {
int iy = 96 + i * 36;
if (y >= iy && y <= iy + 28) {
regIndex = i;
handleRegAction(i);
return;
}
}
} else if (screen == 7) {
if (y >= height - 22 && x >= width / 2) { screen = 6; return; }
for (int i = 0; i < 3; i++) {
int iy = 90 + i * 32;
if (y >= iy && y <= iy + 26) {
verifyIndex = i;
handleVerifyAction(i);
return;
}
}
} else if (screen == 1) {
if (y >= height - 22) {
if (x < width / 2) { menuIndex = 0; screen = 4; }
else { statusIndex = myStatus; screen = 3; }
return;
}
int rowH = Math.max(30, gFontHeight() * 2 + 4);
int maxVis = Math.max(1, (height - 68) / rowH);
for (int v = 0; v < maxVis && (contactScroll + v) < cNick.size(); v++) {
int idx = contactScroll + v;
int iy = 26 + v * rowH;
if (y >= iy && y <= iy + rowH - 2) {
contactIndex = idx;
cUnread.setElementAt("0", idx);
chatScroll = 0;
screen = 2;
return;
}
}
} else if (screen == 2) {
if (y >= height - 22) {
if (x < width / 2) startInput(cNick.elementAt(contactIndex).toString(), "", 2);
else screen = 1;
return;
}
if (y <= 24) sendUserMessage(contactIndex, QUICK_PHRASES[rand.nextInt(QUICK_PHRASES.length)]);
} else if (screen == 5) {
if (y >= height - 24) {
if (x < width / 3) inputBuffer += " ";
else if (x < (width * 2) / 3) {
if (inputBuffer.length() > 0) inputBuffer = inputBuffer.substring(0, inputBuffer.length() - 1);
} else finishInput();
return;
}
int r = (y - 66) / 22;
if (r >= 0 && r < KB_ROWS.length) {
String rowStr = KB_ROWS[r];
int cellW = (width - 12) / rowStr.length();
int c = (x - 6) / Math.max(1, cellW);
if (c >= 0 && c < rowStr.length()) {
kbRow = r; kbCol = c;
inputBuffer += rowStr.charAt(c);
}
}
} else if (screen == 3) {
for (int i = 0; i < 5; i++) {
int iy = 32 + i * 28;
if (y >= iy && y <= iy + 25) { myStatus = i; saveProfile(); screen = 1; return; }
}
} else if (screen == 4) {
for (int i = 0; i < 6; i++) {
int iy = 28 + i * 26;
if (y >= iy && y <= iy + 24) { menuIndex = i; handleMenuAction(i); return; }
}
}
}
private int gFontHeight() {
return Font.getDefaultFont().getHeight();
}
private void handleLoginAction(int idx) {
if (idx == 0) startInput("UIN", myUin, 0);
else if (idx == 1) startInput(tr("nick"), myNick, 1);
else if (idx == 2) myStatus = (myStatus + 1) % 5;
else if (idx == 3) { saveProfile(); playUhOh(); screen = 1; syncOnlineUsersAndMessages(); }
else if (idx == 4) { regIndex = 0; screen = 6; }
}
private void handleSettingsAction(int idx) {
        if (idx == 0) {
            touchEnabled = !touchEnabled;
            saveProfile();
            showBanner(touchEnabled ? tr("touch_on") : tr("touch_off"));
        } else if (idx == 1) {
            lang = (lang + 1) % LANG_NAMES.length;
            saveProfile();
        } else if (idx == 2) {
            themeMode = (themeMode + 1) % 3;
            saveProfile();
        } else if (idx == 3) {
            tzIndex = (tzIndex + 1) % TZ_NAMES.length;
            saveProfile();
        } else if (idx == 4) {
            soundOn = !soundOn;
            saveProfile();
            if (soundOn) playUhOh();
        } else if (idx == 5) {
            screen = 9;
        } else if (idx == 6) {
            screen = prevScreen;
        }
    }

    private void handleRegAction(int idx) {
if (idx == 0) startInput("Email", regEmail, 3);
else if (idx == 1) requestEmailCode(regEmail);
}
private void handleVerifyAction(int idx) {
if (idx == 0) startInput("Code", regCode, 4);
else if (idx == 1) verifyEmailCode(regEmail, regCode);
else if (idx == 2) requestEmailCode(regEmail);
}
private void handleMenuAction(int idx) {
if (idx == 0) startInput("UIN", "", 5);
else if (idx == 1) { showBanner("Sync..."); syncOnlineUsersAndMessages(); screen = 1; }
else if (idx == 2) { statusIndex = myStatus; screen = 3; }
else if (idx == 3) { prevScreen = 1; settingsIndex = 0; screen = 8; }
else if (idx == 4) screen = 0;
else if (idx == 5) screen = 1;
}
private void input() {
int keys = getKeyStates();
if (keyCooldown > 0) return;
if (screen == 0) {
if ((keys & UP_PRESSED) != 0) { loginIndex = (loginIndex + 4) % 5; keyCooldown = 5; }
else if ((keys & DOWN_PRESSED) != 0) { loginIndex = (loginIndex + 1) % 5; keyCooldown = 5; }
else if ((keys & FIRE_PRESSED) != 0) { keyCooldown = 7; handleLoginAction(loginIndex); }
else if ((keys & RIGHT_PRESSED) != 0 || (keys & GAME_B_PRESSED) != 0) { keyCooldown = 7; prevScreen = 0; settingsIndex = 0; screen = 8; }
} else if (screen == 8) {
if ((keys & UP_PRESSED) != 0) { settingsIndex = (settingsIndex + 6) % 7; keyCooldown = 5; }
else if ((keys & DOWN_PRESSED) != 0) { settingsIndex = (settingsIndex + 1) % 7; keyCooldown = 5; }
else if ((keys & LEFT_PRESSED) != 0) {
if (settingsIndex == 1) { lang = (lang + LANG_NAMES.length - 1) % LANG_NAMES.length; saveProfile(); keyCooldown = 5; }
else if (settingsIndex == 2) { themeMode = (themeMode + 2) % 3; saveProfile(); keyCooldown = 5; }
                else if (settingsIndex == 3) { tzIndex = (tzIndex + TZ_NAMES.length - 1) % TZ_NAMES.length; saveProfile(); keyCooldown = 5; }
else if (settingsIndex == 0) { touchEnabled = !touchEnabled; saveProfile(); keyCooldown = 5; }
} else if ((keys & RIGHT_PRESSED) != 0) {
if (settingsIndex == 1) { lang = (lang + 1) % LANG_NAMES.length; saveProfile(); keyCooldown = 5; }
else if (settingsIndex == 2) { themeMode = (themeMode + 1) % 3; saveProfile(); keyCooldown = 5; }
                else if (settingsIndex == 3) { tzIndex = (tzIndex + 1) % TZ_NAMES.length; saveProfile(); keyCooldown = 5; }
else if (settingsIndex == 0) { touchEnabled = !touchEnabled; saveProfile(); keyCooldown = 5; }
} else if ((keys & FIRE_PRESSED) != 0) { keyCooldown = 7; handleSettingsAction(settingsIndex); }
else if ((keys & GAME_B_PRESSED) != 0) { keyCooldown = 7; screen = prevScreen; }
} else if (screen == 9) {
if ((keys & FIRE_PRESSED) != 0 || (keys & RIGHT_PRESSED) != 0 || (keys & GAME_B_PRESSED) != 0) {
keyCooldown = 7;
screen = 8;
}
} else if (screen == 6) {
if ((keys & UP_PRESSED) != 0 || (keys & DOWN_PRESSED) != 0) { regIndex = 1 - regIndex; keyCooldown = 5; }
else if ((keys & FIRE_PRESSED) != 0) { keyCooldown = 7; handleRegAction(regIndex); }
else if ((keys & RIGHT_PRESSED) != 0 || (keys & GAME_B_PRESSED) != 0) { keyCooldown = 7; screen = 0; }
} else if (screen == 7) {
if ((keys & UP_PRESSED) != 0) { verifyIndex = (verifyIndex + 2) % 3; keyCooldown = 5; }
else if ((keys & DOWN_PRESSED) != 0) { verifyIndex = (verifyIndex + 1) % 3; keyCooldown = 5; }
else if ((keys & FIRE_PRESSED) != 0) { keyCooldown = 7; handleVerifyAction(verifyIndex); }
else if ((keys & RIGHT_PRESSED) != 0 || (keys & GAME_B_PRESSED) != 0) { keyCooldown = 7; screen = 6; }
} else if (screen == 1) {
int rowH = Math.max(30, gFontHeight() * 2 + 4);
int maxVis = Math.max(1, (height - 68) / rowH);
if ((keys & UP_PRESSED) != 0) {
contactIndex = (contactIndex + cNick.size() - 1) % cNick.size();
if (contactIndex < contactScroll) contactScroll = contactIndex;
if (contactIndex >= contactScroll + maxVis) contactScroll = Math.max(0, contactIndex - maxVis + 1);
keyCooldown = 5;
} else if ((keys & DOWN_PRESSED) != 0) {
contactIndex = (contactIndex + 1) % cNick.size();
if (contactIndex >= contactScroll + maxVis) contactScroll = contactIndex - maxVis + 1;
if (contactIndex < contactScroll) contactScroll = contactIndex;
keyCooldown = 5;
} else if ((keys & FIRE_PRESSED) != 0) {
keyCooldown = 7;
cUnread.setElementAt("0", contactIndex);
chatScroll = 0;
screen = 2;
} else if ((keys & LEFT_PRESSED) != 0) { keyCooldown = 7; menuIndex = 0; screen = 4; }
else if ((keys & RIGHT_PRESSED) != 0) { keyCooldown = 7; statusIndex = myStatus; screen = 3; }
} else if (screen == 2) {
if ((keys & FIRE_PRESSED) != 0) { keyCooldown = 7; startInput(cNick.elementAt(contactIndex).toString(), "", 2); }
else if ((keys & UP_PRESSED) != 0) { chatScroll++; keyCooldown = 4; }
else if ((keys & DOWN_PRESSED) != 0) { if (chatScroll > 0) chatScroll--; keyCooldown = 4; }
else if ((keys & RIGHT_PRESSED) != 0 || (keys & GAME_B_PRESSED) != 0) { keyCooldown = 7; screen = 1; }
else if ((keys & LEFT_PRESSED) != 0) { keyCooldown = 7; sendUserMessage(contactIndex, QUICK_PHRASES[rand.nextInt(QUICK_PHRASES.length)]); }
} else if (screen == 5) {
if ((keys & UP_PRESSED) != 0) { kbRow = (kbRow + KB_ROWS.length - 1) % KB_ROWS.length; if (kbCol >= KB_ROWS[kbRow].length()) kbCol = KB_ROWS[kbRow].length() - 1; keyCooldown = 5; }
else if ((keys & DOWN_PRESSED) != 0) { kbRow = (kbRow + 1) % KB_ROWS.length; if (kbCol >= KB_ROWS[kbRow].length()) kbCol = KB_ROWS[kbRow].length() - 1; keyCooldown = 5; }
else if ((keys & LEFT_PRESSED) != 0) { kbCol = (kbCol + KB_ROWS[kbRow].length() - 1) % KB_ROWS[kbRow].length(); keyCooldown = 4; }
else if ((keys & RIGHT_PRESSED) != 0) { kbCol = (kbCol + 1) % KB_ROWS[kbRow].length(); keyCooldown = 4; }
else if ((keys & FIRE_PRESSED) != 0) { inputBuffer += KB_ROWS[kbRow].charAt(kbCol); keyCooldown = 6; }
else if ((keys & GAME_A_PRESSED) != 0) { if (inputBuffer.length() > 0) inputBuffer = inputBuffer.substring(0, inputBuffer.length() - 1); keyCooldown = 6; }
else if ((keys & GAME_B_PRESSED) != 0) { finishInput(); keyCooldown = 8; }
} else if (screen == 3) {
if ((keys & UP_PRESSED) != 0) { statusIndex = (statusIndex + 4) % 5; keyCooldown = 5; }
else if ((keys & DOWN_PRESSED) != 0) { statusIndex = (statusIndex + 1) % 5; keyCooldown = 5; }
else if ((keys & FIRE_PRESSED) != 0) { keyCooldown = 7; myStatus = statusIndex; saveProfile(); screen = 1; }
} else if (screen == 4) {
if ((keys & UP_PRESSED) != 0) { menuIndex = (menuIndex + 5) % 6; keyCooldown = 5; }
else if ((keys & DOWN_PRESSED) != 0) { menuIndex = (menuIndex + 1) % 6; keyCooldown = 5; }
else if ((keys & FIRE_PRESSED) != 0) { keyCooldown = 7; handleMenuAction(menuIndex); }
else if ((keys & GAME_B_PRESSED) != 0) { keyCooldown = 7; screen = 1; }
}
}
private void drawIcqFlower(Graphics g, int cx, int cy, int r, int petalColor) {
g.setColor(petalColor);
int pr = Math.max(2, r / 2);
for (int i = 0; i < 8; i++) {
double a = i * Math.PI / 4.0;
int px = cx + (int) (Math.cos(a) * (r - pr + 1));
int py = cy + (int) (Math.sin(a) * (r - pr + 1));
g.fillArc(px - pr, py - pr, pr * 2, pr * 2, 0, 360);
}
g.setColor(0xF39C12);
g.fillArc(cx - pr, cy - pr, pr * 2, pr * 2, 0, 360);
}
private void drawHeader(Graphics g, String title, int statusIdx) {
boolean dark = isDarkTheme();
g.setColor(dark ? 0x0F171E : 0x1B4F72);
g.fillRect(0, 0, width, 24);
g.setColor(dark ? 0x1B2631 : 0x2874A6);
g.fillRect(0, 0, width, 12);
g.setColor(dark ? 0x2E86C1 : 0x5DADE2);
g.drawLine(0, 23, width, 23);
drawIcqFlower(g, 13, 12, 7, STATUS_COLORS[statusIdx]);
g.setColor(0xFFFFFF);
g.drawString(title, 26, 4, Graphics.TOP | Graphics.LEFT);
}
private void drawSoftBar(Graphics g, String leftTxt, String rightTxt) {
boolean dark = isDarkTheme();
g.setColor(dark ? 0x0F171E : 0x1B4F72);
g.fillRect(0, height - 20, width, 20);
g.setColor(dark ? 0x2E86C1 : 0x5DADE2);
g.drawLine(0, height - 20, width, height - 20);
g.setColor(0xFFFFFF);
g.drawString(leftTxt, 6, height - 17, Graphics.TOP | Graphics.LEFT);
g.drawString(rightTxt, width - 6, height - 17, Graphics.TOP | Graphics.RIGHT);
}
private void drawBanner(Graphics g) {
if (statusBannerTimer > 0 && statusBanner.length() > 0) {
g.setColor(0x145A32);
g.fillRect(6, height - 42, width - 12, 18);
g.setColor(0x2ECC71);
g.drawRect(6, height - 42, width - 12, 18);
g.setColor(0xFFFFFF);
String txt = clipToWidth(statusBanner, g.getFont(), width - 20);
g.drawString(txt, width / 2, height - 39, Graphics.TOP | Graphics.HCENTER);
}
}
private String clipToWidth(String s, Font f, int maxW) {
if (f.stringWidth(s) <= maxW) return s;
while (s.length() > 1 && f.stringWidth(s + "..") > maxW) {
s = s.substring(0, s.length() - 1);
}
return s + "..";
}
private void render(Graphics g) {
if (screen == 0) renderLogin(g);
else if (screen == 1) renderContacts(g);
else if (screen == 2) renderChat(g);
else if (screen == 3) renderStatusSelect(g);
else if (screen == 4) renderMenu(g);
else if (screen == 5) renderInput(g);
else if (screen == 6) renderRegisterEmail(g);
else if (screen == 7) renderVerifyCode(g);
else if (screen == 8) renderSettings(g);
else if (screen == 9) renderSupport(g);
drawBanner(g);
}
private void renderSettings(Graphics g) {
boolean dark = isDarkTheme();
g.setColor(dark ? 0x17202A : 0xEBF5FB);
g.fillRect(0, 0, width, height);
drawHeader(g, tr("settings"), myStatus);
String[] items = {
touchEnabled ? tr("touch_on") : tr("touch_off"),
"Язык / Lang: " + LANG_NAMES[lang],
tr("theme"),
            "Время: " + TZ_NAMES[tzIndex],
tr("sound") + ": " + (soundOn ? tr("on") : tr("off")),
tr("support"),
tr("back")
};
for (int i = 0; i < items.length; i++) {
int y = 26 + i * 23;
boolean sel = (i == settingsIndex);
if (i == 0) {
g.setColor(touchEnabled ? (sel ? 0x27AE60 : 0x2ECC71) : (sel ? 0xC0392B : 0xE74C3C));
g.fillRect(12, y, width - 24, 21);
g.setColor(dark ? 0x5DADE2 : 0x1B4F72);
g.drawRect(12, y, width - 24, 21);
g.setColor(0xFFFFFF);
} else {
g.setColor(sel ? 0x2874A6 : (dark ? 0x212F3D : 0xFFFFFF));
g.fillRect(12, y, width - 24, 21);
g.setColor(dark ? 0x5DADE2 : 0x1B4F72);
g.drawRect(12, y, width - 24, 21);
g.setColor(sel ? 0xFFFFFF : (dark ? 0xEAECEE : 0x1B4F72));
}
g.drawString(clipToWidth(items[i], g.getFont(), width - 32), width / 2, y + 4, Graphics.TOP | Graphics.HCENTER);
}
if (!touchEnabled) {
g.setColor(dark ? 0xABB2B9 : 0x7F8C8D);
g.drawString("Кнопки: 2/8, 5-ОК, 4/6", width / 2, height - 38, Graphics.TOP | Graphics.HCENTER);
}
drawSoftBar(g, tr("select"), tr("back"));
}
private void renderSupport(Graphics g) {
boolean dark = isDarkTheme();
g.setColor(dark ? 0x17202A : 0xEBF5FB);
g.fillRect(0, 0, width, height);
drawHeader(g, tr("support"), myStatus);
g.setColor(dark ? 0xFFFFFF : 0x1B4F72);
g.drawString("ICQ Jimm 2007 v2.3", width / 2, 34, Graphics.TOP | Graphics.HCENTER);
g.setColor(dark ? 0x58D68D : 0x1E8449);
g.drawString("Cloud Server 24/7", width / 2, 52, Graphics.TOP | Graphics.HCENTER);
g.setColor(dark ? 0x212F3D : 0xFFFFFF);
g.fillRect(12, 78, width - 24, 66);
g.setColor(dark ? 0x5DADE2 : 0x2874A6);
g.drawRect(12, 78, width - 24, 66);
g.setColor(dark ? 0xF4D03F : 0x1B4F72);
g.drawString(tr("support_mail"), width / 2, 84, Graphics.TOP | Graphics.HCENTER);
Font smallFont = Font.getDefaultFont();
Font prevFont = g.getFont();
g.setFont(smallFont);
g.setColor(dark ? 0xFFFFFF : 0x17202A);
g.drawString("807stro47kasup272", width / 2, 104, Graphics.TOP | Graphics.HCENTER);
g.drawString("portminicraft1@mail.ru", width / 2, 120, Graphics.TOP | Graphics.HCENTER);
g.setFont(prevFont);
g.setColor(0x2E8B57);
g.fillRect(36, height - 52, width - 72, 24);
g.setColor(dark ? 0x5DADE2 : 0x145A32);
g.drawRect(36, height - 52, width - 72, 24);
g.setColor(0xFFFFFF);
g.drawString(tr("back"), width / 2, height - 48, Graphics.TOP | Graphics.HCENTER);
drawSoftBar(g, tr("back"), "");
}
private void renderLogin(Graphics g) {
boolean dark = isDarkTheme();
g.setColor(dark ? 0x17202A : 0xEBF5FB);
g.fillRect(0, 0, width, height);
drawHeader(g, "Jimm ICQ 2007", myStatus);
drawIcqFlower(g, width / 2, 44, 14, STATUS_COLORS[myStatus]);
g.setColor(dark ? 0xEAECEE : 0x1B4F72);
g.drawString(tr("login_title"), width / 2, 61, Graphics.TOP | Graphics.HCENTER);
String[] fields = {
"UIN: " + myUin,
tr("nick") + ": " + myNick,
tr("status") + ": " + getStatusName(myStatus),
tr("connect"),
tr("reg_email")
};
for (int i = 0; i < fields.length; i++) {
int y = 78 + i * 29;
boolean sel = (i == loginIndex);
if (i == 3) {
g.setColor(sel ? 0x27AE60 : 0x2ECC71);
g.fillRect(16, y, width - 32, 24);
g.setColor(0x145A32);
g.drawRect(16, y, width - 32, 24);
g.setColor(0xFFFFFF);
} else if (i == 4) {
g.setColor(sel ? 0x2874A6 : 0x3498DB);
g.fillRect(16, y, width - 32, 24);
g.setColor(0x1B4F72);
g.drawRect(16, y, width - 32, 24);
g.setColor(0xFFFFFF);
} else {
g.setColor(sel ? (dark ? 0x2E4053 : 0xD6EAF8) : (dark ? 0x212F3D : 0xFFFFFF));
g.fillRect(16, y, width - 32, 24);
g.setColor(sel ? 0x5DADE2 : (dark ? 0x566573 : 0xAED6F1));
g.drawRect(16, y, width - 32, 24);
g.setColor(dark ? 0xEAECEE : 0x1B4F72);
}
g.drawString(clipToWidth(fields[i], g.getFont(), width - 40), width / 2, y + 4, Graphics.TOP | Graphics.HCENTER);
}
drawSoftBar(g, tr("select"), tr("settings"));
}
private void renderRegisterEmail(Graphics g) {
boolean dark = isDarkTheme();
g.setColor(dark ? 0x17202A : 0xEBF5FB);
g.fillRect(0, 0, width, height);
drawHeader(g, tr("reg_email"), myStatus);
g.setColor(dark ? 0xEAECEE : 0x1B4F72);
g.drawString("Email:", width / 2, 44, Graphics.TOP | Graphics.HCENTER);
String emailDisp = regEmail.length() > 0 ? clipToWidth(regEmail, g.getFont(), width - 36) : "user@mail.ru";
g.setColor(regIndex == 0 ? (dark ? 0x2E4053 : 0xD6EAF8) : (dark ? 0x212F3D : 0xFFFFFF));
g.fillRect(12, 96, width - 24, 28);
g.setColor(regIndex == 0 ? 0x5DADE2 : (dark ? 0x566573 : 0xAED6F1));
g.drawRect(12, 96, width - 24, 28);
g.setColor(regEmail.length() > 0 ? (dark ? 0xFFFFFF : 0x1B4F72) : 0x85929E);
g.drawString(emailDisp, width / 2, 102, Graphics.TOP | Graphics.HCENTER);
g.setColor(regIndex == 1 ? 0x27AE60 : 0x2ECC71);
g.fillRect(18, 132, width - 36, 28);
g.setColor(0x145A32);
g.drawRect(18, 132, width - 36, 28);
g.setColor(0xFFFFFF);
g.drawString(tr("send_code"), width / 2, 138, Graphics.TOP | Graphics.HCENTER);
drawSoftBar(g, tr("select"), tr("back"));
}
private void renderVerifyCode(Graphics g) {
boolean dark = isDarkTheme();
g.setColor(dark ? 0x17202A : 0xEBF5FB);
g.fillRect(0, 0, width, height);
drawHeader(g, "Email Code", myStatus);
g.setColor(dark ? 0x5DADE2 : 0x2874A6);
g.drawString(clipToWidth(regEmail, g.getFont(), width - 20), width / 2, 44, Graphics.TOP | Graphics.HCENTER);
String[] items = {
"Code: " + (regCode.length() > 0 ? regCode : "____"),
tr("verify_code"),
tr("send_code")
};
for (int i = 0; i < items.length; i++) {
int y = 90 + i * 32;
boolean sel = (i == verifyIndex);
if (i == 1) {
g.setColor(sel ? 0x27AE60 : 0x2ECC71);
g.fillRect(12, y, width - 24, 26);
g.setColor(0x145A32);
g.drawRect(12, y, width - 24, 26);
g.setColor(0xFFFFFF);
} else {
g.setColor(sel ? (dark ? 0x2E4053 : 0xD6EAF8) : (dark ? 0x212F3D : 0xFFFFFF));
g.fillRect(12, y, width - 24, 26);
g.setColor(sel ? 0x5DADE2 : (dark ? 0x566573 : 0xAED6F1));
g.drawRect(12, y, width - 24, 26);
g.setColor(dark ? 0xEAECEE : 0x1B4F72);
}
g.drawString(items[i], width / 2, y + 5, Graphics.TOP | Graphics.HCENTER);
}
drawSoftBar(g, tr("select"), tr("back"));
}
private void renderInput(Graphics g) {
boolean dark = isDarkTheme();
g.setColor(dark ? 0x17202A : 0xEBF5FB);
g.fillRect(0, 0, width, height);
drawHeader(g, inputTitle, myStatus);
g.setColor(dark ? 0x212F3D : 0xFFFFFF);
g.fillRect(8, 30, width - 16, 26);
g.setColor(dark ? 0x5DADE2 : 0x2874A6);
g.drawRect(8, 30, width - 16, 26);
g.setColor(dark ? 0xFFFFFF : 0x17202A);
String disp = inputBuffer + (((tick / 6) % 2 == 0) ? "_" : "");
if (disp.length() > 28) disp = disp.substring(disp.length() - 28);
g.drawString(disp, 12, 36, Graphics.TOP | Graphics.LEFT);
for (int r = 0; r < KB_ROWS.length; r++) {
String rowStr = KB_ROWS[r];
int cellW = (width - 12) / rowStr.length();
for (int c = 0; c < rowStr.length(); c++) {
int kx = 6 + c * cellW;
int ky = 66 + r * 22;
boolean sel = (r == kbRow && c == kbCol);
g.setColor(sel ? 0x2874A6 : (dark ? 0x212F3D : 0xFFFFFF));
g.fillRect(kx, ky, cellW - 1, 20);
g.setColor(dark ? 0x566573 : 0xAED6F1);
g.drawRect(kx, ky, cellW - 1, 20);
g.setColor(sel ? 0xFFFFFF : (dark ? 0xEAECEE : 0x1B4F72));
g.drawString("" + rowStr.charAt(c), kx + cellW / 2, ky + 3, Graphics.TOP | Graphics.HCENTER);
}
}
int by = height - 24;
int w3 = width / 3;
g.setColor(0x2874A6); g.fillRect(2, by, w3 - 4, 22);
g.setColor(0xE74C3C); g.fillRect(w3 + 2, by, w3 - 4, 22);
g.setColor(0x2ECC71); g.fillRect(w3 * 2 + 2, by, w3 - 4, 22);
g.setColor(0xFFFFFF);
g.drawString("Space", w3 / 2, by + 4, Graphics.TOP | Graphics.HCENTER);
g.drawString("Del", w3 + w3 / 2, by + 4, Graphics.TOP | Graphics.HCENTER);
g.drawString("OK", w3 * 2 + w3 / 2, by + 4, Graphics.TOP | Graphics.HCENTER);
}
private void renderContacts(Graphics g) {
boolean dark = isDarkTheme();
g.setColor(dark ? 0x17202A : 0xFFFFFF);
g.fillRect(0, 0, width, height);
drawHeader(g, myNick + " (" + myUin + ")", myStatus);
Font f = g.getFont();
int fh = f.getHeight();
int rowH = Math.max(30, fh * 2 + 4);
int maxVis = Math.max(1, (height - 68) / rowH);
for (int v = 0; v < maxVis && (contactScroll + v) < cNick.size(); v++) {
int i = contactScroll + v;
int y = 26 + v * rowH;
int st = Integer.parseInt((String) cStatus.elementAt(i));
boolean unread = cUnread.elementAt(i).equals("1");
String uin = (String) cUin.elementAt(i);
if (i == contactIndex) {
g.setColor(dark ? 0x2E4053 : 0xD6EAF8); g.fillRect(2, y, width - 4, rowH - 2);
g.setColor(0x5DADE2); g.drawRect(2, y, width - 4, rowH - 2);
}
if (unread && (tick / 5) % 2 == 0) {
g.setColor(0xF39C12); g.fillRect(6, y + 6, 14, 10);
g.setColor(0xFFFFFF); g.drawLine(6, y + 6, 13, y + 11); g.drawLine(20, y + 6, 13, y + 11);
} else {
drawIcqFlower(g, 13, y + 12, 6, STATUS_COLORS[st]);
}
g.setColor(st == 4 ? 0x85929E : (dark ? 0xFFFFFF : 0x1B4F72));
g.drawString((String) cNick.elementAt(i), 26, y + 2, Graphics.TOP | Graphics.LEFT);
g.setColor(dark ? 0xABB2B9 : 0x5D6D7E);
String sub = (pendingBotUin != null && pendingBotUin.equals(uin)) ? "..." : (String) cMood.elementAt(i);
g.drawString(clipToWidth(sub, f, width - 32), 26, y + 2 + fh, Graphics.TOP | Graphics.LEFT);
}
g.setColor(dark ? 0x212F3D : 0xEBF5FB); g.fillRect(0, height - 38, width, 18);
g.setColor(dark ? 0x5DADE2 : 0x2874A6); g.drawString(LANG_NAMES[lang] + (touchEnabled ? "" : " [KEY]"), 6, height - 36, Graphics.TOP | Graphics.LEFT);
drawSoftBar(g, tr("menu"), tr("status"));
}
private void renderChat(Graphics g) {
boolean dark = isDarkTheme();
g.setColor(dark ? 0x141D26 : 0xF8F9F9);
g.fillRect(0, 0, width, height);
String targetUin = (String) cUin.elementAt(contactIndex);
String header = cNick.elementAt(contactIndex) + ((pendingBotUin != null && pendingBotUin.equals(targetUin)) ? " [..]" : "");
int st = Integer.parseInt((String) cStatus.elementAt(contactIndex));
drawHeader(g, header, st);
Font f = g.getFont();
int fh = f.getHeight() + 2;
int y = height - 26;
int skip = chatScroll;
for (int i = msgText.size() - 1; i >= 0 && y > 26; i--) {
if (!msgChatUin.elementAt(i).equals(targetUin)) continue;
if (skip > 0) { skip--; continue; }
boolean fromMe = msgAuthor.elementAt(i).equals("1");
String time = (String) msgTime.elementAt(i);
String text = (String) msgText.elementAt(i);
Vector lines = wrapTextByWidth(text, f, width - 24);
int blockH = fh + 4 + lines.size() * fh + 4;
y -= blockH;
if (y < 25) break;
if (dark) {
g.setColor(fromMe ? 0x1E3A2F : 0x1F2D3D);
g.fillRect(6, y, width - 12, blockH - 3);
g.setColor(fromMe ? 0x2ECC71 : 0x5DADE2);
g.drawRect(6, y, width - 12, blockH - 3);
g.setColor(fromMe ? 0x58D68D : 0x85C1E9);
} else {
g.setColor(fromMe ? 0xEAFAF1 : 0xEBF5FB);
g.fillRect(6, y, width - 12, blockH - 3);
g.setColor(fromMe ? 0x82E0AA : 0x85C1E9);
g.drawRect(6, y, width - 12, blockH - 3);
g.setColor(fromMe ? 0x1E8449 : 0x1B4F72);
}
g.drawString((fromMe ? myNick : (String) cNick.elementAt(contactIndex)) + " (" + time + "):", 10, y + 3, Graphics.TOP | Graphics.LEFT);
g.setColor(dark ? 0xF2F3F4 : 0x17202A);
for (int l = 0; l < lines.size(); l++) {
g.drawString((String) lines.elementAt(l), 10, y + 3 + fh + l * fh, Graphics.TOP | Graphics.LEFT);
}
}
drawSoftBar(g, tr("write"), tr("back"));
}
private Vector wrapTextByWidth(String text, Font f, int maxW) {
Vector res = new Vector();
int pos = 0;
while (pos < text.length()) {
int end = pos + 1;
int lastSpace = -1;
while (end <= text.length()) {
String sub = text.substring(pos, end);
if (f.stringWidth(sub) > maxW) {
end--;
break;
}
if (text.charAt(end - 1) == ' ') lastSpace = end - 1;
end++;
}
if (end > text.length()) end = text.length();
if (end <= pos) end = pos + 1;
if (end < text.length() && lastSpace > pos) {
end = lastSpace + 1;
}
res.addElement(text.substring(pos, end).trim());
pos = end;
}
return res;
}
private void renderStatusSelect(Graphics g) {
boolean dark = isDarkTheme();
g.setColor(dark ? 0x17202A : 0xEBF5FB); g.fillRect(0, 0, width, height);
drawHeader(g, tr("status"), myStatus);
for (int i = 0; i < 5; i++) {
int y = 32 + i * 28;
boolean sel = (i == statusIndex);
g.setColor(sel ? (dark ? 0x2E4053 : 0xD6EAF8) : (dark ? 0x212F3D : 0xFFFFFF)); g.fillRect(10, y, width - 20, 24);
g.setColor(sel ? 0x5DADE2 : (dark ? 0x566573 : 0xAED6F1)); g.drawRect(10, y, width - 20, 24);
drawIcqFlower(g, 24, y + 12, 6, STATUS_COLORS[i]);
g.setColor(dark ? 0xEAECEE : 0x1B4F72); g.drawString(getStatusName(i), 38, y + 5, Graphics.TOP | Graphics.LEFT);
}
drawSoftBar(g, tr("select"), "");
}
private void renderMenu(Graphics g) {
boolean dark = isDarkTheme();
g.setColor(dark ? 0x17202A : 0xEBF5FB); g.fillRect(0, 0, width, height);
drawHeader(g, tr("menu"), myStatus);
String[] items = {
tr("add_uin"),
tr("refresh"),
tr("change_status"),
tr("settings"),
tr("auth_screen"),
tr("back")
};
for (int i = 0; i < items.length; i++) {
int y = 28 + i * 26;
boolean sel = (i == menuIndex);
g.setColor(sel ? 0x2874A6 : (dark ? 0x212F3D : 0xFFFFFF)); g.fillRect(10, y, width - 20, 23);
g.setColor(dark ? 0x5DADE2 : 0x1B4F72); g.drawRect(10, y, width - 20, 23);
g.setColor(sel ? 0xFFFFFF : (dark ? 0xEAECEE : 0x1B4F72)); g.drawString(items[i], 16, y + 4, Graphics.TOP | Graphics.LEFT);
}
drawSoftBar(g, tr("select"), tr("back"));
}
}