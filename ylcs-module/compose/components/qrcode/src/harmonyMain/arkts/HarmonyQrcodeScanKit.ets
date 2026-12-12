import { common } from '@kit.AbilityKit';
import { BusinessError } from '@kit.BasicServicesKit';
import { detectBarcode, scanBarcode, scanCore } from '@kit.ScanKit';

export class HarmonyQrcodeScanKit {
    private readonly options: scanBarcode.ScanOptions = { scanTypes: [scanCore.ScanType.QR_CODE] };

    async scan(context: common.UIAbilityContext): Promise<string> {
        try {
            const result = await scanBarcode.startScanForResult(context, this.options);
            return result.originalValue;
        } catch (error) {
            const failure = error as BusinessError;
            if (failure.code === scanCore.ScanErrorCode.SCAN_SERVICE_CANCELED) return '';
            throw new Error(failure.message);
        }
    }

    async decode(uri: string): Promise<string> {
        const results = await detectBarcode.decode({ uri: uri }, this.options);
        return results.length > 0 ? results[0].originalValue : '';
    }
}
