package com.example.testnfctag;

import android.app.PendingIntent;
import android.content.Intent;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.nfc.tech.NfcA;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.util.Arrays;

public class MainActivity extends AppCompatActivity {
    private NfcAdapter nfcAdapter;
    private PendingIntent pendingIntent;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        nfcAdapter = NfcAdapter.getDefaultAdapter(this);
        if (nfcAdapter == null) {
            Toast.makeText(this, "设备不支持NFC", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        Intent intent = new Intent(this, getClass())
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        pendingIntent = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_MUTABLE);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);

        // 处理所有与NFC相关的意图类型
        String action = intent.getAction();
        if (action != null &&
                (NfcAdapter.ACTION_NDEF_DISCOVERED.equals(action) ||
                        NfcAdapter.ACTION_TECH_DISCOVERED.equals(action) ||
                        NfcAdapter.ACTION_TAG_DISCOVERED.equals(action))) {
            Tag tag = intent.getParcelableExtra(NfcAdapter.EXTRA_TAG);
            if (tag != null) {
                try {
                    // 默认执行完整操作
                    handleTag(tag);
                } catch (IOException e) {
                    Log.e("NFC", "Error: " + e.getMessage(), e);
                    Toast.makeText(this, "操作失败: " + e.getMessage(), Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Log.e("NFC", "Error: " + e.getMessage(), e);
                    Toast.makeText(this, "操作失败: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        }
    }

    // NTAG213寄存器地址常量
    private static final byte ACCESS_PAGE = 0x29;  // 41 - ACCESS在Byte 0, AUTH0在Byte 3
    private static final byte AUTHLIM_PAGE = 0x2A; // 42 - AUTHLIM在Byte 0
    private static final byte PWD_PAGE = 0x2B;     // 43
    private static final byte PACK_PAGE = 0x2C;    // 44
    private static final byte NDEF_START_PAGE = 0x04; // 4
    private static final int NDEF_END_PAGE = 0x27;    // 39

    private void handleTag(Tag tag) throws Exception {
        // 定义密码和PACK
        byte[] password = {(byte) 0x33, (byte) 0x34, (byte) 0x36, (byte) 0x37};
        byte[] pack = {(byte) 0x9A, (byte) 0xBC};

//         ===== 选项1: 标签写坏了，完全重置标签 =====
//         取消下面的注释来重置标签（会清除所有数据和密码）
         String resetResult = resetTagToFactory(tag);
         Log.d("NFC", "重置结果:\n" + resetResult);
         Toast.makeText(this, "标签重置完成", Toast.LENGTH_LONG).show();

        // ===== 选项2: 正常流程 =====
//         // 重置密码保护
//        resetPasswordProtection(tag, password);
        
//        // 设置密码和权限
//        setPasswordAndAccessControl(tag, password, pack);
//
//        // 设置车牌号
//        String plateNumber = "车牌AAACCC001";
//        writePlateNumber(tag, password, plateNumber);
//
//        // 读取车牌号验证
//        String readData = readPlateNumber(tag, password);
//        Log.d("NFC", "验证读取结果: " + readData);
//        Toast.makeText(this, "操作完成，读取结果: " + readData, Toast.LENGTH_SHORT).show();
    }

    /**
     * 1. 设置密码和访问控制权限
     * @param tag NFC标签
     * @param password 4字节密码
     * @param pack 2字节PACK
     * @throws Exception 操作异常
     */
    private void setPasswordAndAccessControl(Tag tag, byte[] password, byte[] pack) throws Exception {
        NfcA nfcA = NfcA.get(tag);
        nfcA.connect();
        try {
            // 先认证标签
            authenticate(nfcA, password);
            Log.d("NFC", "[设置密码] 认证成功");
            
            // 1. 写入PWD
            byte[] pwdCommand = {(byte) 0xA2, PWD_PAGE, password[0], password[1], password[2], password[3]};
            nfcA.transceive(pwdCommand);
            Log.d("NFC", "[设置密码] PWD写入成功");

            // 2. 写入PACK
            byte[] packCommand = {(byte) 0xA2, PACK_PAGE, pack[0], pack[1], 0x00, 0x00};
            nfcA.transceive(packCommand);
            Log.d("NFC", "[设置密码] PACK写入成功");

            // 3. 配置ACCESS和AUTH0
            // ACCESS (Byte 0): 0x31 = PROT=1, READ=01, WRITE=01 (读写都需要密码)
            // AUTH0 (Byte 3): 0x04 = 从第4页开始保护
            byte[] accessConfig = {(byte) 0x31, (byte) 0x00, (byte) 0x00, (byte) 0x04};
            byte[] accessCommand = {(byte) 0xA2, ACCESS_PAGE, accessConfig[0], accessConfig[1], accessConfig[2], accessConfig[3]};
            nfcA.transceive(accessCommand);
            Log.d("NFC", "[设置密码] ACCESS配置成功: " + bytesToHex(accessConfig));

            // 4. 配置AUTHLIM
            byte[] authLimCommand = {(byte) 0xA2, AUTHLIM_PAGE, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x00};
            nfcA.transceive(authLimCommand);
            Log.d("NFC", "[设置密码] AUTHLIM配置成功");
            
            Log.d("NFC", "[设置密码] 密码和权限设置完成");
        } finally {
            if (nfcA != null) {
                try { nfcA.close(); } catch (IOException ignored) {}
            }
        }
    }

    /**
     * 2. 写入车牌号
     * @param tag NFC标签
     * @param password 密码
     * @param plateNumber 车牌号字符串
     * @throws Exception 操作异常
     */
    private void writePlateNumber(Tag tag, byte[] password, String plateNumber) throws Exception {
        NfcA nfcA = NfcA.get(tag);
        nfcA.connect();
        try {
            // 认证
            authenticate(nfcA, password);
            Log.d("NFC", "[写入车牌] 认证成功");
            
            // 清空数据区
            clearNdefDataArea(nfcA, NDEF_START_PAGE, NDEF_END_PAGE);
            Log.d("NFC", "[写入车牌] 数据区已清空");
            
            // 写入车牌数据
            byte[] dataBytes = plateNumber.getBytes("UTF-8");
            Log.d("NFC", "[写入车牌] 数据: " + plateNumber + ", 字节: " + bytesToHex(dataBytes));
            
            int pagesNeeded = (dataBytes.length + 3) / 4;
            for (int i = 0; i < pagesNeeded; i++) {
                int pageOffset = NDEF_START_PAGE + i;
                byte[] pageData = new byte[4];
                for (int j = 0; j < 4; j++) {
                    int byteIndex = i * 4 + j;
                    pageData[j] = (byteIndex < dataBytes.length) ? dataBytes[byteIndex] : 0x00;
                }
                byte[] writeCommand = {(byte) 0xA2, (byte) pageOffset, pageData[0], pageData[1], pageData[2], pageData[3]};
                nfcA.transceive(writeCommand);
            }
            Log.d("NFC", "[写入车牌] 车牌写入成功: " + plateNumber);
        } finally {
            if (nfcA != null) {
                try { nfcA.close(); } catch (IOException ignored) {}
            }
        }
    }

    /**
     * 3. 读取车牌号
     * @param tag NFC标签
     * @param password 密码
     * @return 读取到的车牌号字符串
     * @throws Exception 操作异常
     */
    private String readPlateNumber(Tag tag, byte[] password) throws Exception {
        NfcA nfcA = NfcA.get(tag);
        nfcA.connect();
        try {
            // 认证
            authenticate(nfcA, password);
            Log.d("NFC", "[读取车牌] 认证成功");
            
            // 读取数据
            String result = readDataWithNfcA(nfcA, NDEF_START_PAGE, NDEF_END_PAGE);
            Log.d("NFC", "[读取车牌] 读取结果: " + result);
            return result;
        } finally {
            if (nfcA != null) {
                try { nfcA.close(); } catch (IOException ignored) {}
            }
        }
    }

    /**
     * 4. 重置密码保护（清除密码）
     * @param tag NFC标签
     * @param currentPassword 当前密码
     * @throws Exception 操作异常
     */
    private void resetPasswordProtection(Tag tag, byte[] currentPassword) throws Exception {
        // 调用现有的clearPasswordProtection方法
        clearPasswordProtection(tag, currentPassword);
    }

    /**
     * 重置标签到出厂状态（清除所有数据和密码保护）
     * 用于标签写坏或需要完全重置的情况
     * @param tag NFC标签
     * @return 重置结果描述
     */
    public String resetTagToFactory(Tag tag) {
        StringBuilder result = new StringBuilder();
        result.append("开始重置标签...\n");
        
        // 尝试多种密码进行认证
        byte[][] passwordsToTry = {
            {(byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x00},  // 默认空密码
            {(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF},  // 工厂默认
            {(byte) 0x12, (byte) 0x34, (byte) 0x56, (byte) 0x78},  // 常用测试密码
            {(byte) 0x33, (byte) 0x34, (byte) 0x36, (byte) 0x37},  // 项目默认密码
        };
        
        NfcA nfcA = NfcA.get(tag);
        try {
            nfcA.connect();
            result.append("标签已连接\n");
            
            // 1. 尝试认证
            byte[] workingPassword = null;
            for (byte[] pwd : passwordsToTry) {
                try {
                    byte[] authCmd = new byte[]{(byte) 0x1B, pwd[0], pwd[1], pwd[2], pwd[3]};
                    byte[] response = nfcA.transceive(authCmd);
                    if (response != null && response.length == 2) {
                        workingPassword = pwd;
                        result.append("认证成功，使用密码: ").append(bytesToHex(pwd)).append("\n");
                        break;
                    }
                } catch (IOException e) {
                    // 继续尝试下一个密码
                }
            }
            
            if (workingPassword == null) {
                result.append("警告: 无法认证，尝试直接重置...\n");
            }
            
            // 2. 读取当前配置状态
            try {
                byte[] readCmd = {(byte) 0x30, ACCESS_PAGE};
                byte[] readResult = nfcA.transceive(readCmd);
                if (readResult != null && readResult.length >= 4) {
                    result.append("当前配置 - ACCESS: ").append(String.format("%02X", readResult[0]))
                          .append(", AUTH0: ").append(String.format("%02X", readResult[3])).append("\n");
                    
                    boolean cfgLocked = (readResult[0] & 0x80) != 0;
                    if (cfgLocked) {
                        result.append("警告: CFGLCK已设置，配置页面被永久锁定！\n");
                    }
                }
            } catch (IOException e) {
                result.append("无法读取配置: ").append(e.getMessage()).append("\n");
            }
            
            // 3. 清空NDEF数据区（用户数据区）
            result.append("清空用户数据区...\n");
            int clearedPages = 0;
            for (int page = NDEF_START_PAGE; page <= NDEF_END_PAGE; page++) {
                try {
                    // 每次写入前重新认证（如果需要）
                    if (workingPassword != null) {
                        try {
                            byte[] authCmd = new byte[]{(byte) 0x1B, workingPassword[0], workingPassword[1], workingPassword[2], workingPassword[3]};
                            nfcA.transceive(authCmd);
                        } catch (IOException ignored) {}
                    }
                    
                    byte[] clearCmd = {(byte) 0xA2, (byte) page, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x00};
                    nfcA.transceive(clearCmd);
                    clearedPages++;
                } catch (IOException e) {
                    result.append("  页面 ").append(page).append(" 清空失败: ").append(e.getMessage()).append("\n");
                }
            }
            result.append("已清空 ").append(clearedPages).append(" 个数据页面\n");
            
            // 4. 尝试清除密码保护配置
            result.append("尝试清除密码保护...\n");
            
            // 4.1 清除ACCESS和AUTH0
            try {
                if (workingPassword != null) {
                    byte[] authCmd = new byte[]{(byte) 0x1B, workingPassword[0], workingPassword[1], workingPassword[2], workingPassword[3]};
                    nfcA.transceive(authCmd);
                }
                byte[] clearAccess = {(byte) 0xA2, ACCESS_PAGE, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0xFF};
                nfcA.transceive(clearAccess);
                result.append("  ACCESS已重置\n");
            } catch (IOException e) {
                result.append("  ACCESS重置失败: ").append(e.getMessage()).append("\n");
            }
            
            // 4.2 清除AUTHLIM
            try {
                if (workingPassword != null) {
                    byte[] authCmd = new byte[]{(byte) 0x1B, workingPassword[0], workingPassword[1], workingPassword[2], workingPassword[3]};
                    nfcA.transceive(authCmd);
                }
                byte[] clearAuthLim = {(byte) 0xA2, AUTHLIM_PAGE, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x00};
                nfcA.transceive(clearAuthLim);
                result.append("  AUTHLIM已重置\n");
            } catch (IOException e) {
                result.append("  AUTHLIM重置失败: ").append(e.getMessage()).append("\n");
            }
            
            // 4.3 清除PACK
            try {
                if (workingPassword != null) {
                    byte[] authCmd = new byte[]{(byte) 0x1B, workingPassword[0], workingPassword[1], workingPassword[2], workingPassword[3]};
                    nfcA.transceive(authCmd);
                }
                byte[] clearPack = {(byte) 0xA2, PACK_PAGE, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x00};
                nfcA.transceive(clearPack);
                result.append("  PACK已重置\n");
            } catch (IOException e) {
                result.append("  PACK重置失败: ").append(e.getMessage()).append("\n");
            }
            
            // 4.4 清除PWD（最后清除）
            try {
                if (workingPassword != null) {
                    byte[] authCmd = new byte[]{(byte) 0x1B, workingPassword[0], workingPassword[1], workingPassword[2], workingPassword[3]};
                    nfcA.transceive(authCmd);
                }
                byte[] clearPwd = {(byte) 0xA2, PWD_PAGE, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x00};
                nfcA.transceive(clearPwd);
                result.append("  PWD已重置\n");
            } catch (IOException e) {
                result.append("  PWD重置失败: ").append(e.getMessage()).append("\n");
            }
            
            result.append("重置完成！\n");
            
        } catch (Exception e) {
            result.append("重置过程出错: ").append(e.getMessage()).append("\n");
        } finally {
            if (nfcA != null) {
                try {
                    nfcA.close();
                } catch (IOException ignored) {}
            }
        }
        
        return result.toString();
    }

    /**
     * 清除标签密码保护
     *
     * @param tag             NFC标签
     * @param currentPassword 当前密码
     * @throws Exception 操作异常
     */
    public void clearPasswordProtection(Tag tag, byte[] currentPassword) throws Exception {
        Exception lastException = null;
        // NTAG213的寄存器地址 - 根据NXP数据手册
        // Page 0x29 (41): ACCESS (Byte 0), RFUI (Byte 1-2), AUTH0 (Byte 3)
        // Page 0x2A (42): AUTHLIM (Byte 0), RFUI (Byte 1-3)
        // Page 0x2B (43): PWD (Byte 0-3) - 4字节密码
        // Page 0x2C (44): PACK (Byte 0-1), RFUI (Byte 2-3)
        final byte ACCESS_PAGE = 0x29;  // 41
        final byte AUTHLIM_PAGE = 0x2A; // 42
        final byte PWD_PAGE = 0x2B;     // 43
        final byte PACK_PAGE = 0x2C;    // 44

        NfcA nfcA = NfcA.get(tag);
        nfcA.connect();

        try {
            // 1. 先尝试使用当前密码认证标签
            boolean authenticated = false;
            try {
                authenticate(nfcA, currentPassword);
                authenticated = true;
                Log.d("NFC", "Authenticated with current password");
            } catch (IOException e) {
                Log.w("NFC", "Authentication failed: " + e.getMessage() + ", will try without auth");
                // 认证失败也继续尝试，可能标签没有密码保护
            }

            // 如果认证成功但标签可能被锁定，尝试读取配置页面查看状态
            if (authenticated) {
                try {
                    byte[] readCmd = {(byte) 0x30, ACCESS_PAGE};
                    byte[] readResult = nfcA.transceive(readCmd);
                    if (readResult != null && readResult.length >= 4) {
                        Log.d("NFC", "Current ACCESS page (0x29): " + bytesToHex(Arrays.copyOfRange(readResult, 0, 4)));
                        Log.d("NFC", "ACCESS=" + String.format("%02X", readResult[0]) +
                                ", AUTH0=" + String.format("%02X", readResult[3]));
                        // 检查CFGLCK位 (Bit 7)
                        boolean cfgLocked = (readResult[0] & 0x80) != 0;
                        if (cfgLocked) {
                            Log.e("NFC", "WARNING: CFGLCK is set! Configuration pages are permanently locked!");
                        }
                    }
                } catch (IOException e) {
                    Log.e("NFC", "Failed to read ACCESS page: " + e.getMessage());
                }
            }

            // 2. 清除密码保护及相关状态
            // 重置顺序：ACCESS -> AUTHLIM -> PACK -> PWD

            // 1. 清除ACCESS（禁用密码保护和读写验证）
            // ACCESS (Byte 0): 0x00 = PROT=0, READ=00, WRITE=00（全部禁用）
            // AUTH0 (Byte 3): 0xFF = 无页面保护
            try {
                byte[] clearAccessCommand = {(byte) 0xA2, ACCESS_PAGE, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0xFF};
                nfcA.transceive(clearAccessCommand);
                Log.d("NFC", "ACCESS cleared: PROT=0, READ/WRITE=disabled, AUTH0=0xFF");
            } catch (IOException e) {
                Log.e("NFC", "Failed to clear ACCESS: " + e.getMessage());
                lastException = e;
            }

            // 2. 清除AUTHLIM（设置为0x00，无认证次数限制）
            try {
                byte[] clearAuthLimCommand = {(byte) 0xA2, AUTHLIM_PAGE, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x00};
                nfcA.transceive(clearAuthLimCommand);
                Log.d("NFC", "AUTHLIM cleared: no limit");
            } catch (IOException e) {
                Log.e("NFC", "Failed to clear AUTHLIM: " + e.getMessage());
                lastException = e;
            }

            // 3. 清除PACK（写入默认值0x00000000）
            try {
                byte[] clearPackCommand = {(byte) 0xA2, PACK_PAGE, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x00};
                nfcA.transceive(clearPackCommand);
                Log.d("NFC", "PACK cleared successfully");
            } catch (IOException e) {
                Log.e("NFC", "Failed to clear PACK: " + e.getMessage());
                lastException = e;
            }

            // 4. 最后清除PWD（写入默认值0x00000000）
            // 注意：PWD清除后，使用当前密码的认证会失效
            try {
                byte[] clearPwdCommand = {(byte) 0xA2, PWD_PAGE, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x00};
                nfcA.transceive(clearPwdCommand);
                Log.d("NFC", "PWD cleared successfully (password reset)");
            } catch (IOException e) {
                Log.e("NFC", "Failed to clear PWD: " + e.getMessage());
                lastException = e;
            }

            if (lastException != null) {
                Log.w("NFC", "Some operations failed, but continuing...");
                // 不抛出异常，让操作继续
            }
            Log.d("NFC", "Password protection clear operation completed");

            Toast.makeText(this, "密码保护清除操作完成", Toast.LENGTH_SHORT).show();

        } finally {
            if (nfcA != null) {
                try {
                    nfcA.close();
                } catch (IOException e) {
                    // 忽略关闭错误
                }
            }
        }
    }

    /**
     * 清空NDEF数据区
     */
    private void clearNdefDataArea(NfcA nfcA, int startPage, int endPage) throws IOException {
        // 向数据区写入0x00
        byte[] emptyPage = {0x00, 0x00, 0x00, 0x00};

        for (int page = startPage; page <= endPage; page++) {
            byte[] clearCommand = {(byte) 0xA2, (byte) page, emptyPage[0], emptyPage[1], emptyPage[2], emptyPage[3]};
            nfcA.transceive(clearCommand);
            Log.d("NFC", "Cleared page " + page);
        }
    }

    /**
     * 认证标签
     */
    private void authenticate(NfcA nfcA, byte[] password) throws IOException {
        // 尝试使用提供的密码认证
        try {
            byte[] authCmd = new byte[]{(byte) 0x1B, password[0], password[1], password[2], password[3]};
            byte[] response = nfcA.transceive(authCmd);
            if (response != null && response.length == 2) {
                Log.d("NFC", "Authenticated with provided password: " + bytesToHex(response));
                return;
            }
        } catch (IOException e) {
            Log.d("NFC", "Provided password auth failed: " + e.getMessage());
        }

        // 尝试使用默认密码认证
        try {
            byte[] authCmd = new byte[]{(byte) 0x1B, (byte) 0x00, (byte) 0x00, (byte) 0x00, (byte) 0x00};
            byte[] response = nfcA.transceive(authCmd);
            if (response != null && response.length == 2) {
                Log.d("NFC", "Authenticated with default password: " + bytesToHex(response));
                return;
            }
        } catch (IOException e) {
            Log.d("NFC", "Default password auth failed: " + e.getMessage());
        }

        // 尝试使用工厂默认密码认证（全FF）
        try {
            byte[] authCmd = new byte[]{(byte) 0x1B, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF};
            byte[] response = nfcA.transceive(authCmd);
            if (response != null && response.length == 2) {
                Log.d("NFC", "Authenticated with factory default password: " + bytesToHex(response));
                return;
            }
        } catch (IOException e) {
            Log.d("NFC", "Factory password auth failed: " + e.getMessage());
        }

        throw new IOException("Authentication failed");
    }

    /**
     * 使用NfcA直接读取数据
     */
    private String readDataWithNfcA(NfcA nfcA, int startPage, int endPage) throws Exception {
        try {
            // 读取数据页
            byte[] allData = new byte[0];
            boolean hasData = false;

            for (int i = 0; i <= endPage - startPage; i++) {
                int pageOffset = startPage + i;
                byte[] readCommand = {(byte) 0x30, (byte) pageOffset};
                byte[] pageData = nfcA.transceive(readCommand);

                // 检查是否读取成功
                if (pageData != null && pageData.length >= 4) {
                    Log.d("NFC", "Read page " + pageOffset + ": " + bytesToHex(pageData));

                    // 检查是否有有效数据
                    boolean pageHasData = false;
                    for (byte b : pageData) {
                        if (b != 0x00 && b != (byte) 0xFF) {
                            pageHasData = true;
                            hasData = true;
                            break;
                        }
                    }

                    if (pageHasData) {
                        // 扩展数组并添加数据
                        byte[] newData = new byte[allData.length + 4];
                        System.arraycopy(allData, 0, newData, 0, allData.length);
                        System.arraycopy(pageData, 0, newData, allData.length, 4);
                        allData = newData;
                    } else if (hasData) {
                        // 如果已经有数据，遇到空页就停止
                        break;
                    }
                } else {
                    break;
                }
            }

            Log.d("NFC", "All read data (raw bytes): " + bytesToHex(allData));
            Log.d("NFC", "Total bytes read: " + allData.length);

            // 找到数据结束位置
            int dataEnd = allData.length;
            for (int i = allData.length - 1; i >= 0; i--) {
                if (allData[i] != 0x00 && allData[i] != (byte) 0xFF) {
                    dataEnd = i + 1;
                    break;
                }
            }

            // 截取有效数据
            if (dataEnd > 0) {
                byte[] validData = Arrays.copyOfRange(allData, 0, dataEnd);
                Log.d("NFC", "Valid data bytes: " + bytesToHex(validData));

                // 尝试多种编码方式解析
                try {
                    // 优先尝试UTF-8
                    String utf8Str = new String(validData, "UTF-8");
                    Log.d("NFC", "Parsed as UTF-8: " + utf8Str);
                    return utf8Str;
                } catch (UnsupportedEncodingException e) {
                    try {
                        // 尝试GBK
                        String gbkStr = new String(validData, "GBK");
                        Log.d("NFC", "Parsed as GBK: " + gbkStr);
                        return gbkStr;
                    } catch (UnsupportedEncodingException e2) {
                        // 尝试ISO-8859-1
                        String isoStr = new String(validData, "ISO-8859-1");
                        Log.d("NFC", "Parsed as ISO-8859-1: " + isoStr);
                        return isoStr;
                    }
                }
            }

            return "";
        } catch (Exception e) {
            Log.e("NFC", "Failed to read with NfcA: " + e.getMessage(), e);
            throw e;
        }
    }

    /**
     * 字节数组转十六进制字符串
     */
    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }

    // 示例：创建ReaderCallback
//    private NfcAdapter.ReaderCallback readerCallback = new NfcAdapter.ReaderCallback() {
//        @Override
//        public void onTagDiscovered(Tag tag) {
//            // 在这里处理发现的Tag，读取/写入数据
//            Log.d("NFC", "Tag discovered: " + tag.toString());
//        }
//    };
    @Override
    protected void onResume() {
        super.onResume();

        if (nfcAdapter != null) {
            // 将techLists参数设置为null以支持所有类型的NFC卡片
            nfcAdapter.enableForegroundDispatch(
                    this, pendingIntent, null, null);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (nfcAdapter != null) {
            nfcAdapter.disableForegroundDispatch(this);
        }
    }
}